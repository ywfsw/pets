package com.tox.tox.pets.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tox.tox.pets.exception.BusinessException;
import com.tox.tox.pets.mapper.PetsMapper;
import com.tox.tox.pets.model.Pets;
import com.tox.tox.pets.model.dto.PetLeaderboardDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 点赞和排行榜服务。
 */
@Service
@RequiredArgsConstructor
public class LikingService {

    private static final String PETS_LEADERBOARD_KEY = "pets:leaderboard";
    private static final String LIKE_COUNT_PREFIX = "pet:like:count:";
    private static final int LEADERBOARD_BATCH_SIZE = 100;
    private static final RedisScript<Long> RECORD_LIKE = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            redis.call('ZADD', KEYS[2], count, ARGV[1])
            return count
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final PetsMapper petsMapper;

    @Transactional
    public void likePet(Long petId) {
        if (petId == null) {
            throw new IllegalArgumentException("Pet ID 不能为空");
        }

        // 持有宠物行锁直到 Redis 写入完成，避免删除和点赞交错后留下孤儿记录。
        if (petsMapper.selectIdForUpdate(petId) == null) {
            throw new BusinessException(404, "宠物不存在");
        }

        redisTemplate.execute(RECORD_LIKE, List.of(LIKE_COUNT_PREFIX + petId, PETS_LEADERBOARD_KEY), petId.toString());
    }

    public long getPetLikeCount(Long petId) {
        if (petId == null) return 0;
        String likeCountKey = LIKE_COUNT_PREFIX + petId;
        String countStr = redisTemplate.opsForValue().get(likeCountKey);
        if (countStr == null) {
            return 0;
        }
        try {
            return Long.parseLong(countStr);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public Map<Long, Long> getPetLikeCounts(List<Long> petIds) {
        if (petIds == null || petIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<String> keys = petIds.stream()
                .map(id -> LIKE_COUNT_PREFIX + id)
                .collect(Collectors.toList());

        List<String> countStrings = redisTemplate.opsForValue().multiGet(keys);

        Map<Long, Long> countsMap = new HashMap<>();
        if (countStrings == null) {
            return countsMap;
        }

        for (int i = 0; i < petIds.size(); i++) {
            Long petId = petIds.get(i);
            String countStr = countStrings.get(i);
            long count = 0L;
            if (countStr != null) {
                try {
                    count = Long.parseLong(countStr);
                } catch (NumberFormatException e) {
                    // (健壮性) 忽略被污染的脏数据
                }
            }
            countsMap.put(petId, count);
        }

        return countsMap;
    }

    /**
     * 删除该宠物的点赞计数和所有新旧格式的排行成员。
     */
    public void removePetLikes(Long petId) {
        ZSetOperations<String, String> leaderboard = redisTemplate.opsForZSet();
        Set<String> members = leaderboard.range(PETS_LEADERBOARD_KEY, 0, -1);
        if (members != null) {
            Object[] matches = members.stream()
                    .filter(member -> petId.equals(getMemberPetId(member)))
                    .toArray();
            if (matches.length > 0) {
                leaderboard.remove(PETS_LEADERBOARD_KEY, matches);
            }
        }
        redisTemplate.delete(LIKE_COUNT_PREFIX + petId);
    }

    public List<PetLeaderboardDTO> getLeaderboard(int topN) {
        List<PetLeaderboardDTO> ranking = new ArrayList<>();
        Set<Long> seenPetIds = new HashSet<>();
        for (long start = 0; ranking.size() < topN; start += LEADERBOARD_BATCH_SIZE) {
            Set<ZSetOperations.TypedTuple<String>> batch = redisTemplate.opsForZSet().reverseRangeWithScores(
                    PETS_LEADERBOARD_KEY, start, start + LEADERBOARD_BATCH_SIZE - 1);
            if (batch == null || batch.isEmpty()) {
                break;
            }

            Map<Long, Double> scores = new LinkedHashMap<>();
            for (ZSetOperations.TypedTuple<String> member : batch) {
                Long petId = getMemberPetId(member.getValue());
                if (petId != null && member.getScore() != null && seenPetIds.add(petId)) {
                    scores.put(petId, member.getScore());
                }
            }
            if (!scores.isEmpty()) {
                Map<Long, Pets> pets = petsMapper.selectBatchIds(scores.keySet()).stream()
                        .collect(Collectors.toMap(Pets::getId, pet -> pet));
                for (Map.Entry<Long, Double> entry : scores.entrySet()) {
                    Pets pet = pets.get(entry.getKey());
                    if (pet != null) {
                        ranking.add(new PetLeaderboardDTO(ranking.size() + 1, pet.getId(), pet.getName(),
                                pet.getProfileImageUrl(), entry.getValue().longValue()));
                        if (ranking.size() == topN) {
                            return ranking;
                        }
                    }
                }
            }
            if (batch.size() < LEADERBOARD_BATCH_SIZE) {
                break;
            }
        }
        return ranking;
    }

    private Long getMemberPetId(String member) {
        if (member == null) {
            return null;
        }
        try {
            JsonNode value = objectMapper.readTree(member);
            if (value == null) {
                return null;
            }
            JsonNode id = value.isObject() ? value.path("petId") : value;
            if (id.isIntegralNumber() && id.canConvertToLong()) {
                return id.longValue();
            }
            return id.isTextual() ? Long.valueOf(id.textValue()) : null;
        } catch (JsonProcessingException | NumberFormatException ignored) {
            return null;
        }
    }
}
