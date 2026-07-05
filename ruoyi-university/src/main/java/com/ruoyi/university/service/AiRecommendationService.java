package com.ruoyi.university.service;

/**
 * AI 智能推荐服务接口
 *
 * @author ruoyi
 */
public interface AiRecommendationService {

    /**
     * 一键智能分析 - 根据用户画像生成 AI 推荐报告
     *
     * @return AI 生成的推荐内容
     */
    String analyze();

    /**
     * AI 对话 - 用户可以追问或咨询
     *
     * @param message 用户输入的消息
     * @return AI 回复内容
     */
    String chat(String message);
}
