package com.sky.controller;

import com.alibaba.druid.support.json.JSONUtils;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.sky.properties.WeChatProperties;
import com.sky.service.OrderService;
import com.wechat.pay.contrib.apache.httpclient.util.AesUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.entity.ContentType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

/**
 * 支付回调控制器 - 微信支付异步通知处理
 *
 * 【工作原理】
 * 1. 用户完成微信支付后，微信服务器会主动请求此接口
 * 2. 请求体是加密的JSON，需要AES解密
 * 3. 解密后提取商户订单号(out_trade_no)
 * 4. 调用 orderService.paySuccess() 修改订单状态 + WebSocket推送
 * 5. 返回 {"code":"SUCCESS","message":"SUCCESS"} 给微信
 *
 * 【请求路径】/notify/paySuccess
 * 【注意】此接口不需要JWT认证！是微信服务器直接调用的
 *
 * 【安全措施】
 * - 使用AES-256-GCM解密验证数据来源
 * - 使用微信商户APIv3密钥作为解密密钥
 *
 * 【面试话术】
 * "微信支付采用异步通知模式，支付成功后微信服务器会回调我们的接口，
 *  数据是AES加密的，我们用商户API密钥解密后更新订单状态。"
 */
@RestController
@RequestMapping("/notify")
@Slf4j
public class PayNotifyController {

    @Autowired
    private OrderService orderService;
    @Autowired
    private WeChatProperties weChatProperties;

    /**
     * 支付成功回调
     *
     * 【完整流程】
     * 1. readData(): 从HttpServletRequest中读取请求体（JSON字符串）
     * 2. decryptData(): AES-256-GCM解密
     * 3. 解析JSON，提取 out_trade_no（商户订单号）和 transaction_id（微信支付交易号）
     * 4. 调用 orderService.paySuccess(outTradeNo) 处理业务
     * 5. responseToWeixin(): 向微信返回成功响应
     *
     * 【注意】如果不返回成功响应，微信会不断重试回调
     */
    @RequestMapping("/paySuccess")
    public void paySuccessNotify(HttpServletRequest request, HttpServletResponse response) throws Exception {
        // 1. 读取请求数据
        String body = readData(request);
        log.info("支付成功回调：{}", body);

        // 2. AES解密
        String plainText = decryptData(body);
        log.info("解密后的文本：{}", plainText);

        // 3. 解析订单号
        JSONObject jsonObject = JSON.parseObject(plainText);
        String outTradeNo = jsonObject.getString("out_trade_no");    // 商户订单号
        String transactionId = jsonObject.getString("transaction_id"); // 微信支付交易号

        log.info("商户平台订单号：{}", outTradeNo);
        log.info("微信支付交易号：{}", transactionId);

        // 4. 业务处理
        orderService.paySuccess(outTradeNo);

        // 5. 响应微信
        responseToWeixin(response);
    }

    /**
     * 从HttpServletRequest中读取请求体
     * 
     * 【实现】使用BufferedReader逐行读取，StringBuilder拼接
     */
    private String readData(HttpServletRequest request) throws Exception {
        BufferedReader reader = request.getReader();
        StringBuilder result = new StringBuilder();
        String line = null;
        while ((line = reader.readLine()) != null) {
            if (result.length() > 0) {
                result.append("\n");
            }
            result.append(line);
        }
        return result.toString();
    }

    /**
     * AES-256-GCM数据解密
     *
     * 【微信通知数据结构】
     * {
     *   "resource": {
     *     "ciphertext": "...",       // 密文
     *     "nonce": "...",            // 随机串
     *     "associated_data": "..."   // 附加数据
     *   }
     * }
     *
     * 【解密参数】
     * - 密钥: weChatProperties.getApiV3Key()
     * - 随机串: resource.nonce
     * - 附加数据: resource.associated_data
     * - 密文: resource.ciphertext
     */
    private String decryptData(String body) throws Exception {
        JSONObject resultObject = JSON.parseObject(body);
        JSONObject resource = resultObject.getJSONObject("resource");
        String ciphertext = resource.getString("ciphertext");
        String nonce = resource.getString("nonce");
        String associatedData = resource.getString("associated_data");

        AesUtil aesUtil = new AesUtil(weChatProperties.getApiV3Key().getBytes(StandardCharsets.UTF_8));
        String plainText = aesUtil.decryptToString(
                associatedData.getBytes(StandardCharsets.UTF_8),
                nonce.getBytes(StandardCharsets.UTF_8),
                ciphertext);

        return plainText;
    }

    /**
     * 响应微信服务器
     *
     * 【要求】返回 HTTP 200 + {"code":"SUCCESS","message":"SUCCESS"}
     * 如果返回非200或不返回，微信会认为通知失败并重试
     */
    private void responseToWeixin(HttpServletResponse response) throws Exception {
        response.setStatus(200);
        HashMap<Object, Object> map = new HashMap<>();  // ⚠️ 泛型应为 <String, String>
        map.put("code", "SUCCESS");
        map.put("message", "SUCCESS");
        response.setHeader("Content-type", ContentType.APPLICATION_JSON.toString());
        response.getOutputStream().write(JSONUtils.toJSONString(map).getBytes(StandardCharsets.UTF_8));
        response.flushBuffer();
    }
}

