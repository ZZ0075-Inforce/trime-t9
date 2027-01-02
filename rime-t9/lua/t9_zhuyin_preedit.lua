-- 九鍵注音：組字區顯示第一個候選的注音（只到你實際按到的地方），
-- 不顯示內部代碼；同時清掉候選字旁邊的注音，讓候選列放得下更多字。
local TONES = { "ˊ", "ˇ", "ˋ", "˙" }
local TONE_CODE = { W = "ˉ", X = "ˊ", Y = "ˇ", Z = "ˋ", [";"] = "˙" }
local KINDS = { phrase = true, user_phrase = true, sentence = true, completion = true }
local SYMBOL = "[\xE3][\x84][\x85-\xA9]" -- ㄅ 到 ㄩ

local function strip_tone(syllable)
  for _, t in ipairs(TONES) do
    if #syllable > #t and syllable:sub(-#t) == t then
      return syllable:sub(1, -#t - 1)
    end
  end
  return syllable
end

local function preedit_of(spelling, typed)
  local out, pos, len = {}, 1, #typed
  for syllable in spelling:gmatch("%S+") do
    while typed:sub(pos, pos) == " " do pos = pos + 1 end -- 左排選注音時加的間隔
    if pos > len then break end
    local text = ""
    for symbol in strip_tone(syllable):gmatch(SYMBOL) do
      if pos > len then break end
      text = text .. symbol
      pos = pos + 1
    end
    local tone = TONE_CODE[typed:sub(pos, pos)]
    if tone then
      text = text .. tone
      pos = pos + 1
    end
    out[#out + 1] = text
  end
  while typed:sub(pos, pos) == " " do pos = pos + 1 end
  if pos <= len then return nil end -- 對不上就保持原樣
  return table.concat(out, " ")
end

-- 只按一顆鍵時，把注音符號本身也放進候選，可以直接打出 ㄅ ㄆ ㄇ。
local EXACT = { l = "ㄅ", m = "ㄆ", n = "ㄇ", o = "ㄈ", p = "ㄉ", q = "ㄊ", r = "ㄋ", s = "ㄌ", t = "ㄍ", u = "ㄎ", v = "ㄏ", w = "ㄐ", x = "ㄑ", y = "ㄒ", z = "ㄓ", A = "ㄔ", B = "ㄕ", C = "ㄖ", D = "ㄗ", E = "ㄘ", F = "ㄙ", G = "ㄚ", H = "ㄛ", I = "ㄜ", J = "ㄝ", K = "ㄞ", L = "ㄟ", M = "ㄠ", N = "ㄡ", O = "ㄢ", P = "ㄣ", Q = "ㄤ", R = "ㄥ", S = "ㄦ", T = "ㄧ", U = "ㄨ", V = "ㄩ" }
local GROUPS = {
  t9_zhuyin = { a = { "ㄅ", "ㄉ", "ㄚ" }, b = { "ㄍ", "ㄐ", "ㄞ" }, c = { "ㄓ", "ㄗ", "ㄢ", "ㄦ" }, d = { "ㄆ", "ㄊ", "ㄛ" }, e = { "ㄎ", "ㄑ", "ㄟ" }, f = { "ㄔ", "ㄘ", "ㄣ", "ㄧ" }, g = { "ㄇ", "ㄋ", "ㄜ" }, h = { "ㄏ", "ㄒ", "ㄠ", "ㄡ" }, i = { "ㄕ", "ㄙ", "ㄤ", "ㄨ" }, j = { "ㄈ", "ㄌ", "ㄝ" }, k = { "ㄖ", "ㄥ", "ㄩ" } },
  t9_zhuyin_classic = { a = { "ㄅ", "ㄆ", "ㄇ", "ㄈ" }, b = { "ㄉ", "ㄊ", "ㄋ", "ㄌ" }, c = { "ㄍ", "ㄎ", "ㄏ" }, d = { "ㄐ", "ㄑ", "ㄒ" }, e = { "ㄓ", "ㄔ", "ㄕ", "ㄖ" }, f = { "ㄗ", "ㄘ", "ㄙ" }, g = { "ㄚ", "ㄛ", "ㄜ", "ㄝ" }, h = { "ㄞ", "ㄟ", "ㄠ", "ㄡ" }, i = { "ㄢ", "ㄣ", "ㄤ", "ㄥ", "ㄦ" }, j = { "ㄧ", "ㄨ", "ㄩ" } },
}
local CHARS_BEFORE_SYMBOLS = 3

-- 回傳：要列出的符號、排在幾個字後面
local function symbols_for(typed, schema_id)
  local code = typed:match("^([a-zA-V])W?$")
  if not code then return nil end
  if EXACT[code] then return { EXACT[code] }, 0 end -- 長按指定的，就是要這一個
  if #typed == 2 then return GROUPS[schema_id][code], CHARS_BEFORE_SYMBOLS end
end

local function filter(input, env)
  local typed = env.engine.context.input
  local symbols, before = symbols_for(typed, env.engine.schema.schema_id)
  local count, first = 0, true

  local function yield_symbols()
    for _, symbol in ipairs(symbols) do
      local cand = Candidate("t9_symbol", 0, #typed, symbol, "")
      cand.preedit = symbol
      yield(cand)
    end
    symbols = nil
  end

  for cand in input:iter() do
    if first then
      first = false
      if cand._end < #typed then before = 0 end -- 沒有一聲的字，符號排最前面
    end
    if symbols and count >= before then yield_symbols() end
    if KINDS[cand.type] and cand.comment:find(SYMBOL) then
      local shown = preedit_of(cand.comment, typed:sub(cand._start + 1, cand._end))
      if shown then cand.preedit = shown end
      cand.comment = ""
      -- 這個音沒有這個聲調時（例如 ㄍㄟ˙），把聲調吃掉並照樣顯示，不要露出代碼
      local tone = cand._end == #typed - 1 and TONE_CODE[typed:sub(-1)]
      if tone and shown and not TONE_CODE[typed:sub(-2, -2)] then
        cand.preedit = shown .. tone
        cand._end = #typed
      end
    end
    yield(cand)
    count = count + 1
  end
  if symbols then yield_symbols() end
end

return filter
