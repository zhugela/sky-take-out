package com.sky.controller.admin;

import com.sky.result.Result;
import com.sky.service.ReportService;
import com.sky.vo.OrderReportVO;
import com.sky.vo.SalesTop10ReportVO;
import com.sky.vo.TurnoverReportVO;
import com.sky.vo.UserReportVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.time.LocalDate;

/**
 * 📊 数据统计报表 Controller
 * 
 * 【职责】：接收前端时间范围参数，调用Service统计数据并返回
 * 【路径前缀】：/admin/report
 * 【共5个接口】：营业额统计、用户统计、订单统计、销量Top10、Excel报表导出
 * 
 * 【设计要点】：
 * 1. @DateTimeFormat 注解将前端传来的字符串日期自动转换为 LocalDate
 * 2. 报表导出接口直接操作 HttpServletResponse 输出流，无返回值
 * 3. 所有统计接口都接收 begin/end 两个时间参数，表示统计区间
 */
@RestController
@RequestMapping("/admin/report")
@Slf4j
@Api(tags = "统计报表相关接口")
public class ReportController {

    @Autowired
    private ReportService reportService;

    /**
     * 📈 营业额数据统计
     * 
     * 【返回格式】：dateList 和 turnoverList 都是逗号分隔的字符串
     * 【原因】：前端图表库（如ECharts）需要的X轴标签和Y轴数据
     * 
     * 示例响应：
     *   dateList: "2026-02-01,2026-02-02,2026-02-03"
     *   turnoverList: "406.0,1520.0,75.0"
     */
    @GetMapping("/turnoverStatistics")
    @ApiOperation("营业额数据统计")
    public Result<TurnoverReportVO> turnoverStatistics(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getTurnover(begin, end));
    }

    /**
     * 👥 用户数据统计
     * 
     * 【返回数据】：每天新增用户数 + 每天累计用户总数
     * 【用途】：展示用户增长趋势图
     */
    @GetMapping("/userStatistics")
    @ApiOperation("用户数据统计")
    public Result<UserReportVO> userStatistics(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getUserStatistics(begin, end));
    }

    /**
     * 📋 订单数据统计
     * 
     * 【返回数据】：
     *   - 每天订单总数列表（orderCountList）
     *   - 每天有效订单数列表（validOrderCountList）
     *   - 时间区间总订单数、总有效订单数
     *   - 订单完成率
     */
    @GetMapping("/ordersStatistics")
    @ApiOperation("订单数据统计")
    public Result<OrderReportVO> orderStatistics(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getOrderStatistics(begin, end));
    }

    /**
     * 🏆 销量排名统计（Top10）
     * 
     * 【实现原理】：
     *   关联 orders 表和 order_detail 表，
     *   按商品名称分组，SUM(数量) 降序排列，取前10
     * 
     * 【注意】：只统计已完成的订单（status=5）
     */
    @GetMapping("/top10")
    @ApiOperation("销量排名统计")
    public Result<SalesTop10ReportVO> top10(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getSalesTop10(begin, end));
    }

    /**
     * 📥 导出运营数据报表（Excel）
     * 
     * 【实现原理】：
     *   1. 查询近30天概览数据（复用WorkspaceService.getBusinessData）
     *   2. 基于 template/运营数据报表模板.xlsx 模板文件
     *   3. 使用 Apache POI 填充数据
     *   4. 通过 HttpServletResponse 输出流下载
     * 
     * 【注意】：该接口无返回值，直接写文件流
     */
    @GetMapping("/export")
    @ApiOperation("导出运营数据报表")
    public void export(HttpServletResponse response) {
        reportService.exportBusinessData(response);
    }
}



