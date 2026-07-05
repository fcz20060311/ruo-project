package com.ruoyi.university.service.impl;

import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.config.AiConfig;
import com.ruoyi.university.domain.Information;
import com.ruoyi.university.domain.Major;
import com.ruoyi.university.service.AiRecommendationService;
import com.ruoyi.university.service.InformationService;
import com.ruoyi.university.service.MajorRecommendationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * AI 智能推荐服务实现 - 基于 DeepSeek API
 *
 * @author ruoyi
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiRecommendationServiceImpl implements AiRecommendationService {

    private final AiConfig.DeepSeekProperties deepSeekProperties;
    private final RestTemplate restTemplate;
    private final InformationService informationService;
    private final MajorRecommendationService majorRecommendationService;

    /**
     * 学科类别映射
     */
    private static final Map<Integer, String> SUBJECT_MAP = new HashMap<>();
    static {
        SUBJECT_MAP.put(1, "历史类（文科）");
        SUBJECT_MAP.put(2, "物理类（理科）");
    }

    /**
     * 高校层次映射
     */
    private static final Map<Integer, String> LEVEL_MAP = new HashMap<>();
    static {
        LEVEL_MAP.put(0, "985高校");
        LEVEL_MAP.put(1, "211高校");
        LEVEL_MAP.put(2, "普通高校");
    }

    /**
     * 高校类型映射
     */
    private static final Map<Integer, String> UNIVERSITY_TYPE_MAP = new HashMap<>();
    static {
        UNIVERSITY_TYPE_MAP.put(1, "综合");  UNIVERSITY_TYPE_MAP.put(2, "工科");
        UNIVERSITY_TYPE_MAP.put(3, "财经");  UNIVERSITY_TYPE_MAP.put(4, "农业");
        UNIVERSITY_TYPE_MAP.put(5, "政法");  UNIVERSITY_TYPE_MAP.put(6, "医药");
        UNIVERSITY_TYPE_MAP.put(7, "林业");  UNIVERSITY_TYPE_MAP.put(8, "师范");
        UNIVERSITY_TYPE_MAP.put(9, "体育");  UNIVERSITY_TYPE_MAP.put(10, "语言");
        UNIVERSITY_TYPE_MAP.put(11, "艺术"); UNIVERSITY_TYPE_MAP.put(12, "民族");
    }

    /**
     * 专业方向映射
     */
    private static final Map<Integer, String> MAJOR_DIRECTION_MAP = new HashMap<>();
    static {
        MAJOR_DIRECTION_MAP.put(1, "工学");   MAJOR_DIRECTION_MAP.put(2, "管理学");
        MAJOR_DIRECTION_MAP.put(3, "经济学"); MAJOR_DIRECTION_MAP.put(4, "文学");
        MAJOR_DIRECTION_MAP.put(5, "医学");   MAJOR_DIRECTION_MAP.put(6, "法学");
        MAJOR_DIRECTION_MAP.put(7, "教育学"); MAJOR_DIRECTION_MAP.put(8, "农学");
        MAJOR_DIRECTION_MAP.put(9, "艺术学"); MAJOR_DIRECTION_MAP.put(10, "哲学");
        MAJOR_DIRECTION_MAP.put(11, "历史学"); MAJOR_DIRECTION_MAP.put(12, "理学");
    }

    /**
     * 地域偏好映射
     */
    private static final Map<Integer, String> REGION_MAP = new HashMap<>();
    static {
        REGION_MAP.put(1, "本省");
        REGION_MAP.put(2, "一线城市（北上广深）");
        REGION_MAP.put(3, "南方城市");
        REGION_MAP.put(4, "北方城市");
        REGION_MAP.put(5, "无要求");
    }

    /**
     * 兴趣映射
     */
    private static final Map<Integer, String> INTEREST_MAP = new HashMap<>();
    static {
        INTEREST_MAP.put(1, "阅读写作"); INTEREST_MAP.put(2, "实验研究");
        INTEREST_MAP.put(3, "编程技术"); INTEREST_MAP.put(4, "艺术创作");
        INTEREST_MAP.put(5, "社交活动"); INTEREST_MAP.put(6, "户外活动");
        INTEREST_MAP.put(7, "手工制作"); INTEREST_MAP.put(8, "商业实践");
    }

    @Override
    public String analyze() {
        Long userId = SecurityUtils.getUserId();
        log.info("用户 {} 请求 AI 智能分析", userId);

        // 1. 获取用户画像
        Information userInfo = informationService.getInformationByUserId(userId);
        if (userInfo == null) {
            return "请先在「高考报名信息」中完善您的个人资料（分数、科类、目标高校层次等），我才能为您提供个性化的智能分析。";
        }

        // 2. 获取推荐结果（已包含院校名称），只取前5条减少prompt
        List<Major> recommendedMajors = majorRecommendationService.recommendMajors();
        List<Major> top5 = recommendedMajors.size() > 5
                ? recommendedMajors.subList(0, 5) : recommendedMajors;

        // 3. 构建 System Prompt（精简版）
        String systemPrompt = buildSystemPrompt(userInfo, top5);

        // 4. 构建 User Message
        String userMessage = "请根据以上我的个人信息和系统推荐的院校数据，为我生成高考志愿分析报告。包括：\n"
                + "1. 📊 个人情况概览\n"
                + "2. 🎯 推荐院校及匹配度分析\n"
                + "3. 📈 冲刺/稳妥/保底三档建议\n"
                + "4. 💡 专业方向建议\n"
                + "5. ⚠️ 注意事项";

        return callDeepSeekApi(systemPrompt, userMessage);
    }

    @Override
    public String chat(String message) {
        Long userId = SecurityUtils.getUserId();
        log.info("用户 {} 请求 AI 对话: {}", userId, message);

        Information userInfo = informationService.getInformationByUserId(userId);
        // 对话模式下只传画像，不重复查推荐
        String systemPrompt = buildSimplePrompt(userInfo);
        return callDeepSeekApi(systemPrompt, message);
    }

    /**
     * 构建 AI 系统提示词（一键分析用，含推荐数据）
     */
    private String buildSystemPrompt(Information userInfo, List<Major> topMajors) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是高考志愿填报专家AI，基于用户画像和院校数据提供个性化建议。\n\n");

        // 用户画像（精简）
        sb.append("## 用户画像\n");
        sb.append("高考分数：").append(userInfo.getScore()).append("分，");
        sb.append("科类：").append(SUBJECT_MAP.getOrDefault(userInfo.getSubject(), "未知")).append("，");
        sb.append("目标层次：").append(LEVEL_MAP.getOrDefault(userInfo.getUniversityLevel(), "未知"));
        if (userInfo.getUniversityType() != null) {
            sb.append("，偏好类型：").append(UNIVERSITY_TYPE_MAP.getOrDefault(userInfo.getUniversityType(), ""));
        }
        if (userInfo.getIdealMajorDirection() != null) {
            sb.append("，专业方向：").append(MAJOR_DIRECTION_MAP.getOrDefault(userInfo.getIdealMajorDirection(), ""));
        }
        if (userInfo.getRegionPreference() != null) {
            sb.append("，地域：").append(REGION_MAP.getOrDefault(userInfo.getRegionPreference(), ""));
        }
        sb.append("\n");

        // 推荐院校（仅 top 5）
        if (topMajors != null && !topMajors.isEmpty()) {
            sb.append("\n## 算法推荐院校（共").append(topMajors.size()).append("条）\n");
            int index = 1;
            for (Major major : topMajors) {
                sb.append(index++).append(". ").append(major.getUniversityName())
                        .append(" - ").append(major.getMajorName())
                        .append("（").append(major.getMinScore2024()).append("分）\n");
            }
        }

        sb.append("\n请用简洁专业的语气回答，引用真实院校名和分数线，不要编造数据。");
        return sb.toString();
    }

    /**
     * 构建简化的 AI 提示词（对话模式，仅画像不含推荐列表）
     */
    private String buildSimplePrompt(Information userInfo) {
        if (userInfo == null) {
            return "你是高考志愿填报专家AI。用户尚未填写个人信息，请引导其完善资料。";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("你是高考志愿填报专家AI。当前用户画像：");
        sb.append("分数").append(userInfo.getScore()).append("，");
        sb.append(SUBJECT_MAP.getOrDefault(userInfo.getSubject(), "")).append("，");
        sb.append("目标").append(LEVEL_MAP.getOrDefault(userInfo.getUniversityLevel(), ""));
        if (userInfo.getIdealMajorDirection() != null) {
            sb.append("，偏好").append(MAJOR_DIRECTION_MAP.getOrDefault(userInfo.getIdealMajorDirection(), ""));
        }
        if (userInfo.getRegionPreference() != null) {
            sb.append("，地域").append(REGION_MAP.getOrDefault(userInfo.getRegionPreference(), ""));
        }
        sb.append("。请简洁回答用户问题，引用真实数据。");
        return sb.toString();
    }

    /**
     * 调用 DeepSeek API
     */
    private String callDeepSeekApi(String systemPrompt, String userMessage) {
        try {
            // 构建请求体
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", deepSeekProperties.getModel());

            // 构建消息列表
            List<Map<String, String>> messages = new ArrayList<>();

            Map<String, String> systemMsg = new HashMap<>();
            systemMsg.put("role", "system");
            systemMsg.put("content", systemPrompt);
            messages.add(systemMsg);

            Map<String, String> userMsg = new HashMap<>();
            userMsg.put("role", "user");
            userMsg.put("content", userMessage);
            messages.add(userMsg);

            requestBody.put("messages", messages);
            requestBody.put("temperature", 0.7);
            requestBody.put("max_tokens", 1200);

            // 设置请求头
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(deepSeekProperties.getApiKey());

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            log.info("调用 DeepSeek API, model={}", deepSeekProperties.getModel());

            ResponseEntity<Map> response = restTemplate.postForEntity(
                    deepSeekProperties.getApiUrl(), request, Map.class);

            if (response.getBody() != null) {
                List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getBody().get("choices");
                if (choices != null && !choices.isEmpty()) {
                    Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
                    if (message != null) {
                        String content = (String) message.get("content");
                        log.info("DeepSeek API 返回成功, 内容长度={}", content != null ? content.length() : 0);
                        return content;
                    }
                }
            }

            log.warn("DeepSeek API 返回格式异常: {}", response.getBody());
            return "抱歉，AI 服务返回了异常结果，请稍后重试。";

        } catch (RestClientException e) {
            log.error("调用 DeepSeek API 网络异常", e);
            if (e.getMessage() != null && e.getMessage().contains("401")) {
                return "AI 服务认证失败，请检查 API Key 配置是否正确。";
            }
            if (e.getMessage() != null && e.getMessage().contains("429")) {
                return "AI 服务请求过于频繁，请稍后重试。";
            }
            return "AI 服务暂时不可用（网络异常），请检查网络连接或稍后重试。\n错误信息：" + e.getMessage();
        } catch (Exception e) {
            log.error("调用 DeepSeek API 未知异常", e);
            return "AI 服务出现未知错误，请稍后重试。\n错误信息：" + e.getMessage();
        }
    }
}
