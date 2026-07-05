package com.ruoyi.web.controller.university;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.university.service.AiRecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * AI 智能推荐控制器
 *
 * @author ruoyi
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/university/ai-recommendation")
public class AiRecommendationController extends BaseController {

    private final AiRecommendationService aiRecommendationService;

    /**
     * 一键智能分析 - 根据用户画像生成 AI 推荐报告
     */
    @PostMapping("/analyze")
    public AjaxResult analyze() {
        String content = aiRecommendationService.analyze();
        return success(Map.of("content", content));
    }

    /**
     * AI 对话 - 追问/咨询
     */
    @PostMapping("/chat")
    public AjaxResult chat(@RequestBody Map<String, String> request) {
        String message = request.getOrDefault("message", "");
        if (message == null || message.trim().isEmpty()) {
            return error("请输入您的问题");
        }
        String content = aiRecommendationService.chat(message.trim());
        return success(Map.of("content", content));
    }
}
