-- 九鍵注音（修改版同文用）：照 SwiftKey 的按法處理聲調鍵、空白鍵和清空鍵。
--   F12 聲調鍵：依序輪流 ˇ ˋ ˊ ˙，再按回到 ˇ。
--   空白鍵：最後一個音還沒有聲調就補一聲；已經有聲調，或這個音沒有一聲，就選第一個候選。
--   F11 清空鍵：把還沒送出的注音全部清掉。
local FIRST = "Y"
local NEXT = { Y = "Z", Z = "X", X = ";", [";"] = "Y", W = "Y" }
local kAccepted, kNoop = 1, 2

local function cycle_tone(ctx)
  local pos = ctx.caret_pos
  if pos == 0 then return end
  local text = ctx.input
  -- 游標停在注音和聲調中間，也算是要換那個聲調
  if not NEXT[text:sub(pos, pos)] and NEXT[text:sub(pos + 1, pos + 1)] then pos = pos + 1 end
  local after = NEXT[text:sub(pos, pos)]
  if pos < #text then
    local head = after and text:sub(1, pos - 1) or text:sub(1, pos)
    ctx.input = head .. (after or FIRST) .. text:sub(pos + 1)
    ctx.caret_pos = #head + 1
  else
    if after then ctx:pop_input(1) end
    ctx:push_input(after or FIRST)
  end
end

-- 所有存在一聲的音（內部代碼，由詞庫的讀音產生）
local FIRST_TONE = {}
for code in ([[A AG AI AK AM AN AO AP AQ AR AU AUG AUH AUL AUO AUP AUQ AUR B BG BI BK BM BN BO BP BQ BR BU BUG BUH BUK BUO BUQ CQ CR CUP D DG DK DM DN DO DP DQ DR DU DUH DUL DUO DUP DUR E EG EK EM EO EP EQ ER EU EUH EUL EUO EUP EUR F FG FK FL FM FN FO FP FQ FR FU FUH FUL FUO FUP FUR G H I K M N O P Q R S T TG TH TJ TM TN TO TP TQ TR U UG UH UK UL UO UP UQ UR V VJ VO VP VR lG lH lK lL lM lO lP lQ lR lT lTJ lTM lTO lTP lTR lU mG mH mK mL mM mN mO mP mQ mR mT mTG mTJ mTM mTO mTP mTR mU nG nH nI nM nO nP nQ nR nT nTJ nTM nTN nTP oG oL oN oO oP oQ oR oU pG pK pM pN pO pQ pR pT pTG pTJ pTM pTN pTO pTR pU pUH pUL pUO pUP pUR qG qK qM qN qO qQ qR qT qTJ qTM qTO qTR qU qUH qUL qUO qUP qUR rG rI rM rO rQ rTJ rTN sG sL sM sN sQ sT sTJ sTM sTN sTR sU sUH sUP sUR tG tI tK tM tN tO tP tQ tR tU tUG tUH tUK tUL tUO tUP tUQ tUR uG uI uK uM uN uO uQ uR uU uUG uUK uUL uUO uUP uUQ uUR vG vI vK vL vM vN vO vQ vR vU vUG vUH vUL vUO vUP vUQ vUR wT wTG wTJ wTM wTN wTO wTP wTQ wTR wV wVJ wVO wVP wVR xT xTG xTJ xTM xTN xTO xTP xTQ xTR xV xVJ xVO xVP xVR yT yTG yTJ yTM yTN yTO yTP yTQ yTR yV yVJ yVO yVP yVR z zG zI zK zM zN zO zP zQ zR zU zUG zUH zUK zUL zUO zUP zUQ zUR]]):gmatch("%S+") do
  FIRST_TONE[#FIRST_TONE + 1] = code
end
-- 九宮格的每顆鍵可能是哪些注音
local KEYS = {
  t9_zhuyin = { a = "[lpG]", b = "[twK]", c = "[zDOS]", d = "[mqH]", e = "[uxL]", f = "[AEPT]", g = "[nrI]", h = "[vyMN]", i = "[BFQU]", j = "[osJ]", k = "[CRV]" },
  t9_zhuyin_classic = { a = "[lmno]", b = "[pqrs]", c = "[tuv]", d = "[wxy]", e = "[zABC]", f = "[DEF]", g = "[GHIJ]", h = "[KLMN]", i = "[OPQRS]", j = "[TUV]" },
}

local function has_first_tone(keys, schema_id)
  if #keys > 3 then return false end
  local pattern = "^" .. keys:gsub("[a-k]", KEYS[schema_id]) .. "$"
  for _, code in ipairs(FIRST_TONE) do
    if code:find(pattern) then return true end
  end
  return false
end

-- 第一個候選的最後一個音有幾個注音
local function last_syllable_length(ctx)
  local candidate = ctx:get_selected_candidate()
  local last = candidate and candidate.preedit:match("(%S+)$")
  return last and #last // 3 or 0 -- 注音符號在 UTF-8 是 3 個位元組
end

local function first_tone(ctx, schema_id)
  local text = ctx.input
  local run = text:match("[a-zA-V]+$") -- 上一個聲調之後打的
  if not run or ctx.caret_pos ~= #text then return kNoop end
  local segment = ctx.composition:back()
  if segment and segment.selected_index > 0 then return kNoop end -- 已經用方向鍵選了別的候選
  local ok = #text == 1 and text:find("^[a-k]$") -- 單獨一顆鍵：順便列出注音符號
    or has_first_tone(run, schema_id)
  if not ok then
    -- 前面有沒打聲調的字，只看最後一個音
    local length = last_syllable_length(ctx)
    ok = length > 0 and length < #run and has_first_tone(run:sub(-length), schema_id)
  end
  if not ok then return kNoop end -- 沒有一聲，空白就是選字
  ctx:push_input("W")
  return kAccepted
end

local function processor(key, env)
  local name = key:repr()
  if name ~= "F12" and name ~= "F11" and name ~= "space" then return kNoop end
  local ctx = env.engine.context
  if ctx:get_option("ascii_mode") then return kNoop end
  if name == "space" then
    return ctx:is_composing() and first_tone(ctx, env.engine.schema.schema_id) or kNoop
  end
  if ctx:is_composing() then
    if name == "F12" then cycle_tone(ctx) else ctx:clear() end
  end
  return kAccepted -- 還沒打注音時按了也不做事，不會傳給 App
end

return processor
