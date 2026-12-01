package com.tox.tox.pets.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tox.tox.pets.exception.BusinessException;
import com.tox.tox.pets.mapper.PetsMapper;
import com.tox.tox.pets.model.Pets;
import com.tox.tox.pets.model.dto.PetLeaderboardDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LikingServiceTest {

    private static final String LEADERBOARD = "pets:leaderboard";

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ZSetOperations<String, String> leaderboard;
    @Mock
    private PetsMapper petsMapper;

    private LikingService service() {
        return new LikingService(redisTemplate, new ObjectMapper(), petsMapper);
    }

    // 删除时清理目标宠物所有版本的排行成员和计数，保留其他宠物。
    @Test
    void removesAllLeaderboardMembersForDeletedPet() {
        String first = "{\"petId\":14,\"name\":\"旧名称\"}";
        String second = "{\"petId\":\"14\",\"name\":\"新名称\"}";
        when(redisTemplate.opsForZSet()).thenReturn(leaderboard);
        when(leaderboard.range(LEADERBOARD, 0, -1))
                .thenReturn(new LinkedHashSet<>(List.of(first, "2", "14", "malformed", second)));

        service().removePetLikes(14L);

        verify(leaderboard).remove(LEADERBOARD, first, "14", second);
        verify(redisTemplate).delete("pet:like:count:14");
    }

    // 排行跳过已删除的宠物和重复成员，使用当前资料并补齐名次。
    @Test
    void fillsRankingWithExistingDistinctPets() {
        Set<ZSetOperations.TypedTuple<String>> firstPage = new LinkedHashSet<>();
        for (long id = 1000; id < 1098; id++) {
            firstPage.add(new DefaultTypedTuple<>(Long.toString(id), 50.0));
        }
        firstPage.add(new DefaultTypedTuple<>("{\"petId\":2,\"name\":\"旧名称\"}", 9.0));
        firstPage.add(new DefaultTypedTuple<>("2", 8.0));

        Pets pet = new Pets();
        pet.setId(2L);
        pet.setName("现名");
        pet.setProfileImageUrl("https://example.com/current.jpg");
        Pets next = new Pets();
        next.setId(5L);
        next.setName("下一名");
        when(redisTemplate.opsForZSet()).thenReturn(leaderboard);
        when(leaderboard.reverseRangeWithScores(LEADERBOARD, 0, 99)).thenReturn(firstPage);
        when(leaderboard.reverseRangeWithScores(LEADERBOARD, 100, 199))
                .thenReturn(Set.of(new DefaultTypedTuple<>("5", 3.0)));
        when(petsMapper.selectBatchIds(any())).thenReturn(List.of(pet), List.of(next));

        assertEquals(List.of(
                new PetLeaderboardDTO(1, 2L, "现名", "https://example.com/current.jpg", 9L),
                new PetLeaderboardDTO(2, 5L, "下一名", null, 3L)
        ), service().getLeaderboard(2));
    }

    // 宠物删除后收到点赞请求时返回 404，且不新增 Redis 数据。
    @Test
    void doesNotWriteLikesForMissingPet() {
        when(petsMapper.selectIdForUpdate(14L)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class, () -> service().likePet(14L));

        assertEquals(404, error.getCode());
        verifyNoInteractions(redisTemplate);
    }

    // 新点赞使用宠物 ID 作为固定的排行成员。
    @Test
    void writesNewLikesWithStableMember() {
        when(petsMapper.selectIdForUpdate(14L)).thenReturn(14L);

        service().likePet(14L);

        verify(redisTemplate).execute(any(RedisScript.class), eq(List.of("pet:like:count:14", LEADERBOARD)), eq("14"));
    }
}
