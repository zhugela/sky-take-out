package com.sky.service.impl;

import com.sky.dto.GoodsSalesDTO;
import com.sky.entity.Orders;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.ReportService;
import com.sky.service.WorkspaceService;
import com.sky.vo.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.StringUtils;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ReportServiceImpl implements ReportService {

    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private WorkspaceService workspaceService;

    // ============================================================
    // 【改进点4】公共工具方法：构建日期列表（消除重复代码）
    // ============================================================

    /**
     * 构建从 begin 到 end 的连续日期列表
     */
    private List<LocalDate> buildDateList(LocalDate begin, LocalDate end) {
        List<LocalDate> dateList = new ArrayList<>();
        LocalDate current = begin;
        while (!current.isAfter(end)) {
            dateList.add(current);
            current = current.plusDays(1);
        }
        return dateList;
    }

    /**
     * 将 Mapper 返回的 List<Map> 转为 Map<LocalDate, Double>
     * 用于营业额等 SUM 结果的快速查找
     */
    private Map<LocalDate, Double> toDoubleDateMap(List<Map<String, Object>> results, String valueKey) {
        Map<LocalDate, Double> map = new HashMap<>();
        for (Map<String, Object> row : results) {
            // MySQL DATE() 返回 java.sql.Date，通过 toString 转为 LocalDate 更安全
            LocalDate date = LocalDate.parse(row.get("date").toString());
            Double value = ((Number) row.get(valueKey)).doubleValue();
            map.put(date, value);
        }
        return map;
    }

    /**
     * 将 Mapper 返回的 List<Map> 转为 Map<LocalDate, Integer>
     * 用于 COUNT 结果的快速查找
     */
    private Map<LocalDate, Integer> toIntDateMap(List<Map<String, Object>> results, String valueKey) {
        Map<LocalDate, Integer> map = new HashMap<>();
        for (Map<String, Object> row : results) {
            LocalDate date = LocalDate.parse(row.get("date").toString());
            Integer value = ((Number) row.get(valueKey)).intValue();
            map.put(date, value);
        }
        return map;
    }

    // ============================================================
    // 1. 营业额统计
    // 【改进点3】Map泛型规范化
    // 【改进点4】逐天N次查询 → 1次GROUP BY查询
    // ============================================================

    /**
     * 根据时间区间统计营业额
     *
     * 【优化前】：N天 = N次DB查询（逐天循环调用 sumByMap）
     * 【优化后】：1次 GROUP BY DATE 查询 + Java端补齐空缺日期
     *
     * @param begin 开始日期
     * @param end   结束日期
     * @return TurnoverReportVO
     */
    public TurnoverReportVO getTurnover(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);

        // 【改进点3】使用泛型 Map<String, Object>
        // 【改进点4】一次 GROUP BY 查询所有天的营业额
        Map<String, Object> params = new HashMap<>();
        params.put("status", Orders.COMPLETED);
        params.put("begin", beginTime);
        params.put("end", endTime);
        List<Map<String, Object>> results = orderMapper.sumByDateRange(params);

        // 转为 Map<LocalDate, Double> 方便按日期查找
        Map<LocalDate, Double> turnoverMap = toDoubleDateMap(results, "turnover");

        // 生成完整日期列表，无数据的天自动填充 0.0
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Double> turnoverList = new ArrayList<>();
        for (LocalDate date : dateList) {
            turnoverList.add(turnoverMap.getOrDefault(date, 0.0));
        }

        return TurnoverReportVO.builder()
                .dateList(StringUtils.join(dateList, ","))
                .turnoverList(StringUtils.join(turnoverList, ","))
                .build();
    }

    // ============================================================
    // 2. 用户统计
    // 【改进点3】Map泛型规范化
    // 【改进点4】逐天2N次查询 → 2次查询（1次GROUP BY + 1次累计基数）
    // ============================================================

    /**
     * 根据时间区间统计用户数量
     *
     * 【优化前】：N天 × 2次查询 = 2N次DB查询
     * 【优化后】：
     *   1. 1次 GROUP BY 查询每天新增用户
     *   2. 1次 COUNT 查询 begin 前一天的累计用户总数（作为基数）
     *   3. Java端通过累加新增用户计算每天的总用户数
     *
     * @param begin 开始日期
     * @param end   结束日期
     * @return UserReportVO
     */
    @Override
    public UserReportVO getUserStatistics(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);

        // 【改进点4】一次 GROUP BY 查询所有天的新增用户数
        Map<String, Object> params = new HashMap<>();
        params.put("begin", beginTime);
        params.put("end", endTime);
        List<Map<String, Object>> results = userMapper.countByDateRange(params);
        Map<LocalDate, Integer> newUserMap = toIntDateMap(results, "count");

        // 查询 begin 前一天的累计用户总数（作为基数），只需1次查询
        Map<String, Object> baseParams = new HashMap<>();
        baseParams.put("end", LocalDateTime.of(begin.minusDays(1), LocalTime.MAX));
        Integer baseTotal = userMapper.countByMap(baseParams);
        baseTotal = baseTotal == null ? 0 : baseTotal;

        // 遍历日期列表，累加新增用户得到每天的总用户数
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Integer> newUserList = new ArrayList<>();
        List<Integer> totalUserList = new ArrayList<>();

        int runningTotal = baseTotal;
        for (LocalDate date : dateList) {
            int newUser = newUserMap.getOrDefault(date, 0);
            runningTotal += newUser;
            newUserList.add(newUser);
            totalUserList.add(runningTotal);
        }

        return UserReportVO.builder()
                .dateList(StringUtils.join(dateList, ","))
                .newUserList(StringUtils.join(newUserList, ","))
                .totalUserList(StringUtils.join(totalUserList, ","))
                .build();
    }

    // ============================================================
    // 3. 订单统计
    // 【改进点3】Map泛型规范化
    // 【改进点4】逐天2N次查询 → 2次GROUP BY查询
    // 【改进点6】Stream空列表安全
    // ============================================================

    /**
     * 根据时间区间统计订单数量
     *
     * 【优化前】：N天 × 2次查询 = 2N次DB查询 + reduce().get() 不安全
     * 【优化后】：2次 GROUP BY 查询 + mapToInt().sum() 安全求和
     *
     * @param begin 开始日期
     * @param end   结束日期
     * @return OrderReportVO
     */
    public OrderReportVO getOrderStatistics(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);

        // 【改进点4】一次查询所有天的总订单数（status=null，不限状态）
        Map<String, Object> allParams = new HashMap<>();
        allParams.put("begin", beginTime);
        allParams.put("end", endTime);
        List<Map<String, Object>> allResults = orderMapper.countByDateRange(allParams);
        Map<LocalDate, Integer> orderCountMap = toIntDateMap(allResults, "count");

        // 【改进点4】一次查询所有天的有效订单数（status=5，已完成）
        Map<String, Object> validParams = new HashMap<>();
        validParams.put("status", Orders.COMPLETED);
        validParams.put("begin", beginTime);
        validParams.put("end", endTime);
        List<Map<String, Object>> validResults = orderMapper.countByDateRange(validParams);
        Map<LocalDate, Integer> validOrderCountMap = toIntDateMap(validResults, "count");

        // 生成日期列表和每天的数据
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Integer> orderCountList = new ArrayList<>();
        List<Integer> validOrderCountList = new ArrayList<>();

        for (LocalDate date : dateList) {
            orderCountList.add(orderCountMap.getOrDefault(date, 0));
            validOrderCountList.add(validOrderCountMap.getOrDefault(date, 0));
        }

        // 【改进点6】Stream空列表安全：mapToInt().sum() 空列表时返回0，不会抛异常
        int totalOrderCount = orderCountList.stream().mapToInt(Integer::intValue).sum();
        int validOrderCount = validOrderCountList.stream().mapToInt(Integer::intValue).sum();

        // 除零防御
        Double orderCompletionRate = 0.0;
        if (totalOrderCount != 0) {
            orderCompletionRate = (double) validOrderCount / totalOrderCount;
        }

        return OrderReportVO.builder()
                .dateList(StringUtils.join(dateList, ","))
                .orderCountList(StringUtils.join(orderCountList, ","))
                .validOrderCountList(StringUtils.join(validOrderCountList, ","))
                .totalOrderCount(totalOrderCount)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .build();
    }

    // ============================================================
    // 4. 销量排名Top10（无需改动，已经是1次查询）
    // ============================================================

    /**
     * 查询指定时间区间内的销量排名top10
     * @param begin
     * @param end
     * @return
     */
    public SalesTop10ReportVO getSalesTop10(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);
        List<GoodsSalesDTO> goodsSalesDTOList = orderMapper.getSalesTop10(beginTime, endTime);

        String nameList = StringUtils.join(
                goodsSalesDTOList.stream().map(GoodsSalesDTO::getName).collect(Collectors.toList()), ",");
        String numberList = StringUtils.join(
                goodsSalesDTOList.stream().map(GoodsSalesDTO::getNumber).collect(Collectors.toList()), ",");

        return SalesTop10ReportVO.builder()
                .nameList(nameList)
                .numberList(numberList)
                .build();
    }

    // ============================================================
    // 5. 导出运营数据报表
    // 【改进点5】CompletableFuture 并行查询30天明细
    // 【改进点7】设置Content-Type和Content-Disposition响应头
    // ============================================================

    /**
     * 导出近30天的运营数据报表
     *
     * 【优化前】：串行执行30次 getBusinessData 查询
     * 【优化后】：
     *   - 设置Excel响应头（Content-Type + Content-Disposition）
     *   - CompletableFuture 并行查询30天明细数据（线程池限制10并发）
     *
     * @param response HttpServletResponse
     */
    public void exportBusinessData(HttpServletResponse response) {
        // 【改进点7】设置响应头，让浏览器正确识别文件类型和文件名
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition",
                "attachment; filename=business_report_" + LocalDate.now() + ".xlsx");

        LocalDate begin = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now().minusDays(1);

        // 查询30天概览数据（复用WorkspaceService）
        BusinessDataVO businessData = workspaceService.getBusinessData(
                LocalDateTime.of(begin, LocalTime.MIN),
                LocalDateTime.of(end, LocalTime.MAX));

        InputStream inputStream = this.getClass().getClassLoader()
                .getResourceAsStream("template/运营数据报表模板.xlsx");
        // 【改进点5】创建有界线程池，限制并发数防止DB连接池耗尽
        ExecutorService executor = Executors.newFixedThreadPool(10);
        try {
            XSSFWorkbook excel = new XSSFWorkbook(inputStream);
            XSSFSheet sheet = excel.getSheet("Sheet1");

            // 填充概览数据
            sheet.getRow(1).getCell(1).setCellValue(begin + "至" + end);
            XSSFRow row = sheet.getRow(3);
            row.getCell(2).setCellValue(businessData.getTurnover());
            row.getCell(4).setCellValue(businessData.getOrderCompletionRate());
            row.getCell(6).setCellValue(businessData.getNewUsers());
            row = sheet.getRow(4);
            row.getCell(2).setCellValue(businessData.getValidOrderCount());
            row.getCell(4).setCellValue(businessData.getUnitPrice());

            // 【改进点5】并行查询30天明细数据
            List<CompletableFuture<BusinessDataVO>> futures = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                LocalDate date = begin.plusDays(i);
                futures.add(CompletableFuture.supplyAsync(() ->
                        workspaceService.getBusinessData(
                                LocalDateTime.of(date, LocalTime.MIN),
                                LocalDateTime.of(date, LocalTime.MAX)
                        ), executor));
            }

            // 等待所有查询完成，按顺序填充Excel
            for (int i = 0; i < 30; i++) {
                LocalDate date = begin.plusDays(i);
                BusinessDataVO dailyData = futures.get(i).join();
                row = sheet.getRow(7 + i);
                row.getCell(1).setCellValue(date.toString());
                row.getCell(2).setCellValue(dailyData.getTurnover());
                row.getCell(3).setCellValue(dailyData.getValidOrderCount());
                row.getCell(4).setCellValue(dailyData.getOrderCompletionRate());
                row.getCell(5).setCellValue(dailyData.getUnitPrice());
                row.getCell(6).setCellValue(dailyData.getNewUsers());
            }

            // 通过输出流将文件下载到客户端浏览器
            ServletOutputStream out = response.getOutputStream();
            excel.write(out);
            out.flush();
            out.close();
            excel.close();

        } catch (IOException e) {
            log.error("导出运营数据报表失败", e);
        } finally {
            // 确保线程池关闭
            executor.shutdown();
        }
    }
}
