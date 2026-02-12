package com.sky.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;

@Data
public class CategoryDTO implements Serializable {

    //主键（新增时为空，修改时必填）
    private Long id;

    //类型 1 菜品分类 2 套餐分类
    @NotNull(message = "分类类型不能为空")
    @Min(value = 1, message = "分类类型只能为1或2")
    @Max(value = 2, message = "分类类型只能为1或2")
    private Integer type;

    //分类名称
    @NotBlank(message = "分类名称不能为空")
    @Size(min = 2, max = 20, message = "分类名称长度为2-20个字符")
    private String name;

    //排序
    @NotNull(message = "排序不能为空")
    @Min(value = 0, message = "排序值不能为负数")
    @Max(value = 999, message = "排序值不能超过999")
    private Integer sort;

}
