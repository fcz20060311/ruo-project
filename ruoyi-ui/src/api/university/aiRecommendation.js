import request from '@/utils/request'

/**
 * 一键智能分析 - AI 根据用户画像生成推荐报告
 */
export function aiAnalyze() {
  return request({
    url: '/university/ai-recommendation/analyze',
    method: 'post',
    timeout: 60000
  })
}

/**
 * AI 对话 - 追问/咨询
 * @param {string} message 用户输入的消息
 */
export function aiChat(message) {
  return request({
    url: '/university/ai-recommendation/chat',
    method: 'post',
    data: { message },
    timeout: 60000
  })
}
