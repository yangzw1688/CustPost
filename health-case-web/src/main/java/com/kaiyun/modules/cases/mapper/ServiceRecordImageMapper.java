package com.kaiyun.modules.cases.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kaiyun.modules.cases.entity.ServiceRecordImage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface ServiceRecordImageMapper
        extends BaseMapper<ServiceRecordImage> {
    /** 历史文件必须能精确对应到授权范围内的案件。 */
    @Select("SELECT i.file_url FROM service_record_image i JOIN service_record r ON r.id=i.service_record_id "
            + "WHERE i.file_url=#{url} AND ${@com.kaiyun.modules.auth.service.DataScope@recordFilter()}")
    List<String> findVisibleUrls(@Param("url") String url);

    /** 确认指定历史附件地址是否归属于该手机号的案件。 */
    @Select("SELECT i.file_url FROM service_record_image i JOIN service_record r ON r.id = i.service_record_id "
            + "WHERE r.phone = #{phone} AND i.file_url = #{url}")
    List<String> findOwnedUrls(@Param("phone") String phone, @Param("url") String url);
}
