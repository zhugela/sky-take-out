package com.sky.dto;

import com.sky.entity.SetmealDish;
import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
public class SetmealDTO implements Serializable {

    // 主键（新增时为空，修改时必填）
    private Long id;

    // 分类id
    @NotNull(message = "分类ID不能为空")
    private Long categoryId;

    // 套餐名称
    @NotBlank(message = "套餐名称不能为空")
    @Size(min = 2, max = 32, message = "套餐名称长度应在2-32位之间")
    private String name;

    // 套餐价格
    @NotNull(message = "套餐价格不能为空")
    @DecimalMin(value = "0.01", message = "套餐价格必须大于0")
    @DecimalMax(value = "99999.99", message = "套餐价格不能超过99999.99")
    private BigDecimal price;

    // 状态 0:停用 1:启用
    private Integer status;

    // 描述信息
    @Size(max = 255, message = "描述信息不能超过255个字符")
    private String description;

    // 图片
    private String image;

    // 套餐菜品关系
    @NotEmpty(message = "套餐必须包含至少一个菜品")
    private List<SetmealDish> setmealDishes = new ArrayList<>();

}
