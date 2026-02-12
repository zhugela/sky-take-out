package com.sky.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.io.Serializable;

@Data
public class SetmealPageQueryDTO implements Serializable {

    @Min(value = 1, message = "页码最小值为1")
    private int page = 1;

    @Min(value = 1, message = "每页记录数最小为1")
    @Max(value = 100, message = "每页记录数最大为100")
    private int pageSize = 10;

    private String name;

    // 分类id
    private Integer categoryId;

    // 状态 0表示禁用 1表示启用
    @Min(value = 0, message = "状态值只能为0或1")
    @Max(value = 1, message = "状态值只能为0或1")
    private Integer status;

}
