package com.tox.tox.pets.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tox.tox.pets.model.Pets;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 宠物档案主表 Mapper 接口
 * </p>
 *
 * @author tox
 * @since 2025-11-13
 */
@Mapper
public interface PetsMapper extends BaseMapper<Pets> {

    /**
     * 锁定现存的宠物行，避免点赞写入时被并发删除。
     */
    @Select("SELECT id FROM pets WHERE id = #{id} FOR UPDATE")
    Long selectIdForUpdate(@Param("id") Long id);
}
