package com.sky.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.io.Serializable;

@Data
public class CategoryPageQueryDTO implements Serializable {

    //页码
    @Min(value = 1, message = "页码最小值为1")
    private int page = 1;

    //每页记录数
    @Min(value = 1, message = "每页记录数最小为1")
    @Max(value = 100, message = "每页记录数最大为100")
    private int pageSize = 10;

    //分类名称
    private String name;

    //分类类型 1菜品分类  2套餐分类
    @Min(value = 1, message = "分类类型只能为1或2")
    @Max(value = 2, message = "分类类型只能为1或2")
    private Integer type;

}
