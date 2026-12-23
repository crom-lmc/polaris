package com.laimengchao.sso.cms.module.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 推广页演示预约提交入参 */
@Data
public class DemoBookingRequest {

    @NotBlank(message = "单位名称不能为空")
    @Size(max = 200, message = "单位名称过长")
    private String company;

    @NotBlank(message = "联系人与方式不能为空")
    @Size(max = 200, message = "联系人与方式过长")
    private String contact;

    @Size(max = 40, message = "关注场景过长")
    private String topic;

    @Size(max = 1000, message = "补充说明过长")
    private String note;
}
