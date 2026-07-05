<template>
  <div class="app-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <h2>🤖 AI 智能推荐</h2>
      <p class="subtitle">基于 DeepSeek 大模型，结合你的个人画像和院校数据，为你提供个性化志愿填报建议</p>
    </div>

    <el-row :gutter="20">
      <!-- 左侧：用户画像 + 操作区 -->
      <el-col :span="8">
        <!-- 用户画像卡片 -->
        <el-card class="profile-card" shadow="hover">
          <div slot="header" class="card-header">
            <span>📋 我的画像</span>
          </div>
          <el-skeleton :loading="loadingProfile" animated>
            <template #default>
              <div v-if="userInfo" class="profile-info">
                <div class="info-row">
                  <span class="info-label">高考分数：</span>
                  <span class="info-value highlight">{{ userInfo.score }}分</span>
                </div>
                <div class="info-row">
                  <span class="info-label">报考科类：</span>
                  <span class="info-value">{{ userInfo.subject === 1 ? '历史类（文科）' : '物理类（理科）' }}</span>
                </div>
                <div class="info-row">
                  <span class="info-label">目标层次：</span>
                  <span class="info-value">{{ levelMap[userInfo.universityLevel] }}</span>
                </div>
                <div class="info-row" v-if="userInfo.universityType">
                  <span class="info-label">偏好类型：</span>
                  <span class="info-value">{{ typeMap[userInfo.universityType] }}</span>
                </div>
                <div class="info-row" v-if="userInfo.idealMajorDirection">
                  <span class="info-label">专业方向：</span>
                  <span class="info-value">{{ directionMap[userInfo.idealMajorDirection] }}</span>
                </div>
                <div class="info-row" v-if="userInfo.regionPreference">
                  <span class="info-label">地域偏好：</span>
                  <span class="info-value">{{ regionMap[userInfo.regionPreference] }}</span>
                </div>
              </div>
              <div v-else class="no-profile">
                <el-alert
                  title="尚未填写高考报名信息"
                  type="warning"
                  description="请先前往「高考报名信息」页面完善你的个人资料，然后才能使用 AI 智能推荐。"
                  show-icon
                  :closable="false"
                />
              </div>
            </template>
          </el-skeleton>
        </el-card>

        <!-- 操作按钮 -->
        <div class="action-area">
          <el-button
            type="primary"
            icon="el-icon-cpu"
            :loading="analyzing"
            :disabled="!userInfo"
            class="analyze-btn"
            @click="handleAnalyze"
          >
            {{ analyzing ? 'AI 正在分析中...' : '🚀 一键智能分析' }}
          </el-button>
          <p class="btn-hint" v-if="userInfo">点击按钮，AI 将根据你的画像数据生成个性化推荐报告</p>
        </div>
      </el-col>

      <!-- 右侧：AI 分析结果 -->
      <el-col :span="16">
        <el-card class="result-card" shadow="hover">
          <div slot="header" class="card-header">
            <span>💡 AI 分析结果</span>
            <el-button
              type="text"
              icon="el-icon-delete"
              :disabled="!aiResult"
              @click="handleClear"
              style="float: right; color: #909399;"
            >
              清空
            </el-button>
          </div>

          <!-- 加载状态 -->
          <el-skeleton :loading="analyzing" :rows="8" animated />

          <!-- AI 结果展示 -->
          <div v-if="aiResult && !analyzing" class="ai-result" v-html="renderedResult"></div>

          <!-- 空状态 -->
          <div v-if="!aiResult && !analyzing" class="empty-state">
            <i class="el-icon-chat-dot-round empty-icon"></i>
            <p>点击左侧「一键智能分析」开始获取 AI 推荐</p>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 追问区域 -->
    <el-card class="chat-card" shadow="hover" style="margin-top: 20px;">
      <div slot="header" class="card-header">
        <span>💬 继续追问</span>
        <span class="header-hint" v-if="chatHistory.length > 0">已对话 {{ chatHistory.length }} 轮</span>
      </div>

      <!-- 对话历史 -->
      <div class="chat-history" v-if="chatHistory.length > 0">
        <div
          v-for="(msg, index) in chatHistory"
          :key="index"
          :class="['chat-message', msg.role === 'user' ? 'chat-user' : 'chat-ai']"
        >
          <div class="chat-avatar">
            {{ msg.role === 'user' ? '👤' : '🤖' }}
          </div>
          <div class="chat-bubble" v-html="renderMarkdown(msg.content)"></div>
        </div>
      </div>

      <!-- 输入框 -->
      <div class="chat-input-area">
        <el-input
          v-model="chatInput"
          type="textarea"
          :rows="2"
          placeholder="例如：我这些推荐院校中，哪个就业前景最好？或者：冲刺档能不能再多推荐几所？"
          :disabled="chatting"
          @keydown.native.enter.ctrl="handleChat"
        />
        <div class="chat-actions">
          <span class="input-hint">Ctrl + Enter 发送</span>
          <el-button
            type="primary"
            size="small"
            icon="el-icon-s-promotion"
            :loading="chatting"
            :disabled="!chatInput.trim()"
            @click="handleChat"
          >
            {{ chatting ? '思考中...' : '发送' }}
          </el-button>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script>
import { aiAnalyze, aiChat } from "@/api/university/aiRecommendation";
import { listInformationByUserId } from "@/api/university/information";

export default {
  data() {
    return {
      // 用户画像
      loadingProfile: false,
      userInfo: null,

      // 一键分析
      analyzing: false,
      aiResult: "",

      // 追问
      chatting: false,
      chatInput: "",
      chatHistory: [],

      // 映射表
      levelMap: { 0: "985高校", 1: "211高校", 2: "普通高校" },
      typeMap: {
        1: "综合", 2: "工科", 3: "财经", 4: "农业", 5: "政法", 6: "医药",
        7: "林业", 8: "师范", 9: "体育", 10: "语言", 11: "艺术", 12: "民族"
      },
      directionMap: {
        1: "工学", 2: "管理学", 3: "经济学", 4: "文学", 5: "医学", 6: "法学",
        7: "教育学", 8: "农学", 9: "艺术学", 10: "哲学", 11: "历史学", 12: "理学"
      },
      regionMap: {
        1: "本省", 2: "一线城市（北上广深）", 3: "南方城市", 4: "北方城市", 5: "无要求"
      }
    };
  },
  computed: {
    renderedResult() {
      return this.renderMarkdown(this.aiResult);
    }
  },
  created() {
    this.fetchUserInfo();
  },
  methods: {
    /**
     * 获取当前用户画像
     */
    fetchUserInfo() {
      this.loadingProfile = true;
      // 通过 store 中的 userId 查询画像
      const userId = this.$store.state.user.id;
      if (!userId) {
        this.loadingProfile = false;
        return;
      }
      listInformationByUserId(userId)
        .then((response) => {
          // response.data 可能是数组或单个对象
          if (Array.isArray(response.data)) {
            this.userInfo = response.data.length > 0 ? response.data[0] : null;
          } else {
            this.userInfo = response.data;
          }
        })
        .catch(() => {
          // 无画像时静默处理
          this.userInfo = null;
        })
        .finally(() => {
          this.loadingProfile = false;
        });
    },

    /**
     * 一键智能分析
     */
    handleAnalyze() {
      if (!this.userInfo) {
        this.$message.warning("请先完善高考报名信息");
        return;
      }
      this.analyzing = true;
      this.aiResult = "";
      aiAnalyze()
        .then((response) => {
          this.aiResult = response.data.content;
          this.$message.success("AI 分析完成");
        })
        .catch(() => {
          this.$message.error("AI 分析失败，请稍后重试");
        })
        .finally(() => {
          this.analyzing = false;
        });
    },

    /**
     * 追问发送
     */
    handleChat() {
      const msg = this.chatInput.trim();
      if (!msg) return;

      this.chatting = true;
      // 先加入用户消息
      this.chatHistory.push({ role: "user", content: msg });
      this.chatInput = "";

      aiChat(msg)
        .then((response) => {
          this.chatHistory.push({ role: "ai", content: response.data.content });
        })
        .catch(() => {
          this.chatHistory.push({ role: "ai", content: "抱歉，AI 服务响应失败，请稍后再试。" });
        })
        .finally(() => {
          this.chatting = false;
          // 滚动到底部
          this.$nextTick(() => {
            const history = document.querySelector(".chat-history");
            if (history) {
              history.scrollTop = history.scrollHeight;
            }
          });
        });
    },

    /**
     * 清空结果
     */
    handleClear() {
      this.aiResult = "";
      this.chatHistory = [];
      this.$message.success("已清空");
    },

    /**
     * 简单 Markdown 渲染
     */
    renderMarkdown(text) {
      if (!text) return "";
      return text
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        // 粗体
        .replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>")
        // 标题
        .replace(/^### (.+)$/gm, "<h4>$1</h4>")
        .replace(/^## (.+)$/gm, "<h3>$1</h3>")
        .replace(/^# (.+)$/gm, "<h2>$1</h2>")
        // 无序列表
        .replace(/^- (.+)$/gm, "<li>$1</li>")
        .replace(/(<li>.*<\/li>)/s, "<ul>$1</ul>")
        // 换行
        .replace(/\n\n/g, "<br><br>")
        .replace(/\n/g, "<br>");
    }
  }
};
</script>

<style scoped>
/* 页面标题 */
.page-header {
  margin-bottom: 24px;
}

.page-header h2 {
  font-size: 24px;
  color: #2c3e50;
  margin: 0 0 8px 0;
}

.subtitle {
  font-size: 14px;
  color: #909399;
  margin: 0;
}

/* 卡片标题 */
.card-header {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

/* 用户画像 */
.profile-card {
  margin-bottom: 20px;
}

.profile-info {
  padding: 0;
}

.info-row {
  display: flex;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid #f2f3f5;
}

.info-row:last-child {
  border-bottom: none;
}

.info-label {
  color: #909399;
  font-size: 14px;
}

.info-value {
  color: #303133;
  font-size: 14px;
  font-weight: 500;
}

.info-value.highlight {
  color: #e6a23c;
  font-size: 18px;
  font-weight: 700;
}

.no-profile {
  padding: 10px 0;
}

/* 操作区域 */
.action-area {
  text-align: center;
  margin-bottom: 20px;
}

.analyze-btn {
  width: 100%;
  height: 50px;
  font-size: 16px;
  letter-spacing: 1px;
}

.btn-hint {
  color: #c0c4cc;
  font-size: 12px;
  margin-top: 10px;
}

/* 结果区域 */
.result-card {
  min-height: 400px;
}

.ai-result {
  line-height: 1.8;
  font-size: 14px;
  color: #303133;
  padding: 10px;
  background: #fafbfc;
  border-radius: 8px;
  max-height: 600px;
  overflow-y: auto;
}

.ai-result >>> h2 {
  font-size: 18px;
  color: #409eff;
  margin: 16px 0 8px 0;
  border-bottom: 1px solid #e4e7ed;
  padding-bottom: 4px;
}

.ai-result >>> h3 {
  font-size: 16px;
  color: #303133;
  margin: 12px 0 6px 0;
}

.ai-result >>> h4 {
  font-size: 15px;
  color: #606266;
  margin: 10px 0 4px 0;
}

.ai-result >>> strong {
  color: #e6a23c;
  font-weight: 600;
}

.ai-result >>> ul {
  padding-left: 20px;
  margin: 8px 0;
}

.ai-result >>> li {
  margin: 4px 0;
  line-height: 1.6;
}

/* 空状态 */
.empty-state {
  text-align: center;
  padding: 80px 0;
  color: #c0c4cc;
}

.empty-icon {
  font-size: 64px;
  margin-bottom: 16px;
}

.empty-state p {
  font-size: 14px;
}

/* 对话区域 */
.header-hint {
  font-size: 12px;
  color: #c0c4cc;
  font-weight: normal;
}

.chat-history {
  max-height: 400px;
  overflow-y: auto;
  padding: 10px 0;
}

.chat-message {
  display: flex;
  margin-bottom: 16px;
  align-items: flex-start;
}

.chat-user {
  flex-direction: row-reverse;
}

.chat-avatar {
  font-size: 32px;
  margin: 0 10px;
  flex-shrink: 0;
}

.chat-bubble {
  max-width: 75%;
  padding: 12px 16px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.6;
}

.chat-user .chat-bubble {
  background: #409eff;
  color: #fff;
  border-top-right-radius: 4px;
}

.chat-ai .chat-bubble {
  background: #f2f3f5;
  color: #303133;
  border-top-left-radius: 4px;
}

.chat-ai .chat-bubble >>> strong {
  color: #e6a23c;
}

.chat-ai .chat-bubble >>> h3 {
  font-size: 15px;
  margin: 8px 0 4px 0;
}

.chat-ai .chat-bubble >>> li {
  margin: 2px 0;
}

/* 输入区域 */
.chat-input-area {
  margin-top: 16px;
  border-top: 1px solid #ebeef5;
  padding-top: 16px;
}

.chat-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 10px;
}

.input-hint {
  font-size: 12px;
  color: #c0c4cc;
}
</style>
