package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 菜品口味
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DishFlavor implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    
    // 菜品id
    private Long dishId;

    // 口味名称
    @NotBlank(message = "口味名称不能为空")
    @Size(max = 32, message = "口味名称不能超过32个字符")
    private String name;

    // 口味数据list（JSON数组格式）
    @NotBlank(message = "口味选项不能为空")
    @Size(max = 255, message = "口味选项不能超过255个字符")
    private String value;

}
