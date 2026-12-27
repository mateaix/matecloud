const ICON_URLS = import.meta.glob('../assets/model-icons/*.{svg,png,webp}', {
  eager: true,
  query: '?url',
  import: 'default',
}) as Record<string, string>

function urlByFile(file: string): string | undefined {
  const hit = Object.keys(ICON_URLS).find((p) => p.endsWith('/' + file))
  return hit ? ICON_URLS[hit] : undefined
}

const PROVIDER_ICON_FILE: Record<string, string> = {
  openai: 'openai.svg',
  gpt: 'openai.svg',
  anthropic: 'anthropic.svg',
  claude: 'anthropic.svg',
  deepseek: 'deepseek.svg',
  qwen: 'qwen.svg',
  dashscope: 'qwen.svg',
  aliyun: 'qwen.svg',
  tongyi: 'qwen.svg',
  bailian: 'qwen.svg',
  zhipu: 'zhipu.svg',
  glm: 'zhipu.svg',
  bigmodel: 'zhipu.svg',
  minimax: 'minimax.png',
  moonshot: 'moonshot.svg',
  kimi: 'moonshot.svg',
  gemini: 'gemini.svg',
  google: 'gemini.svg',
  siliconflow: 'siliconflow.svg',
  silicon: 'siliconflow.svg',
  openrouter: 'openrouter.png',
  ollama: 'ollama.svg',
  volces: 'volces.svg',
  volcengine: 'volces.svg',
  doubao: 'volces.svg',
  ark: 'volces.svg',
  hunyuan: 'hunyuan.svg',
  tencent: 'hunyuan.svg',
  spark: 'spark.svg',
  iflytek: 'spark.svg',
  xfyun: 'spark.svg',
  groq: 'groq.png',
  modelscope: 'modelscope.png',
  mimo: 'mimo.svg',
  xiaomi: 'mimo.svg',
  azure: 'azure.svg',
  baichuan: 'baichuan.svg',
  cohere: 'cohere.svg',
  grok: 'grok.svg',
  xai: 'grok.svg',
  huggingface: 'huggingface.svg',
  hf: 'huggingface.svg',
  jina: 'jina.svg',
  wenxin: 'wxyy.png',
  ernie: 'wxyy.png',
  baidu: 'wxyy.png',
  xinference: 'xinference.svg',
  openllm: 'openllm.svg',
  replicate: 'replicate.svg',
  onnx: 'onnx.svg',
  llamacpp: 'llamacpp.svg',
  'llama.cpp': 'llamacpp.svg',
  mlx: 'mlx.svg',
  custom: 'custom-provider.svg',
  'custom-openai': 'custom-provider.svg',
}

export const customProviderLogo = urlByFile('custom-provider.svg') || ''

export function getProviderLogo(codeOrRef?: string | null): string {
  const raw = (codeOrRef || '').trim()
  if (!raw) return customProviderLogo
  const providerPart = raw.includes('/') ? raw.slice(0, raw.indexOf('/')) : raw
  const normalized = providerPart.trim().toLowerCase()
  const direct = PROVIDER_ICON_FILE[normalized]
  if (direct) {
    return urlByFile(direct) || customProviderLogo
  }
  const base = normalized.split(/[-_]/)[0]
  if (base && base !== normalized && PROVIDER_ICON_FILE[base]) {
    return urlByFile(PROVIDER_ICON_FILE[base]) || customProviderLogo
  }
  return customProviderLogo
}
