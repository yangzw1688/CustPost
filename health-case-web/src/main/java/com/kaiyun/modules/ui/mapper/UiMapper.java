package com.kaiyun.modules.ui.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kaiyun.modules.ui.entity.Ui;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface UiMapper extends BaseMapper<Ui> {
    /** 按编号读取并锁定素材记录，避免并发修改相互覆盖。 */
    @Select("SELECT * FROM ui WHERE id = #{id} FOR UPDATE")
    Ui selectForUpdate(@Param("id") Long id);

}
