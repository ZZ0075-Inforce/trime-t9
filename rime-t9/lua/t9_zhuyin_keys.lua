-- 九鍵注音（修改版同文用）：照 SwiftKey 的按法處理聲調鍵、空白鍵和清空鍵，
-- 並且算出左排要列的注音。
--   F12 聲調鍵：依序輪流 ˇ ˋ ˊ ˙，再按回到 ˇ。
--   空白鍵：最後一個音還沒有聲調就補一聲；已經有聲調，或這個音沒有一聲，就選第一個候選。
--   F11 清空鍵：把還沒送出的注音全部清掉。
--   左排注音：還沒選字的第一個音可能是哪些注音，放在屬性 t9_readings 給 App 顯示；
--     App 把點到的那一個寫進屬性 t9_pick，這裡就把那幾顆鍵換成指定的注音。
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

-- 所有的讀音，由常用到少用：{ 代碼, 有哪些聲調 }
local SYLLABLES, IS_SYLLABLE, FIRST_TONE = {}, {}, {}
for code, tones in require("t9_zhuyin_data"):gmatch("(%a+):(%S+)") do
  SYLLABLES[#SYLLABLES + 1] = { code, tones }
  IS_SYLLABLE[code] = true
  if tones:find("W", 1, true) then FIRST_TONE[#FIRST_TONE + 1] = code end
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

-- ---------- 左排注音 ----------
local CODES = "lmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUV" -- ㄅ 到 ㄩ
local SYMBOL = "\xE3\x84[\x85-\xA9]"
local DELIMITER = " "

local function to_symbols(code)
  return (code:gsub("%a", function(c) return "\xE3\x84" .. string.char(0x84 + CODES:find(c, 1, true)) end))
end

local function to_code(symbols)
  local out = ""
  for s in symbols:gmatch(SYMBOL) do
    local i = s:byte(3) - 0x84
    out = out .. CODES:sub(i, i)
  end
  return out
end

-- 還沒選字的那一段從哪裡開始、打了什麼。剛從左排選過的，還原成原本按的鍵，才能改選別的。
local function unselected(ctx, env)
  local segment = ctx.composition:back()
  if ctx.input == "" or not segment or segment.status == "kSelected" or segment.status == "kConfirmed" then return end
  local start = segment._start
  local text = ctx.input:sub(start + 1)
  local pick = env.pick
  if pick then
    if pick.start == start and text:sub(1, #pick.now) == pick.now then
      text = pick.was .. text:sub(#pick.now + 1)
    else
      env.pick = nil
    end
  end
  if text:find("^%a") and not text:find("^[W-Z]") then return start, text end
end

local function readings(text, schema_id)
  local run = text:match("^[a-zA-V]+")
  local n = math.min(3, #run)
  local tone = n == #run and text:match("^[W-Z;]", n + 1)
  local class = {}
  for i = 1, n do class[i] = run:sub(i, i):gsub("[a-k]", KEYS[schema_id]) end

  local function collect(check_tone)
    local out, seen = {}, {}
    local function possible(from, to, whole) -- 這幾顆鍵能不能組成一個音
      local pattern = "^" .. table.concat(class, "", from, to) .. (whole and "$" or "")
      for _, s in ipairs(SYLLABLES) do
        if s[1]:find(pattern) and not (check_tone and tone and not s[2]:find(tone, 1, true)) then return true end
      end
      return false
    end
    for length = n, 1, -1 do
      local full = length == n
      local typing = full and n == #run and not tone -- 這個音可能還沒打完
      local pattern = "^" .. table.concat(class, "", 1, length)
      local rest_ok = full or possible(length + 1, n, tone ~= nil)
      for _, s in ipairs(SYLLABLES) do
        if s[1]:find(pattern) then
          local head = s[1]:sub(1, length)
          local ok
          if #s[1] == length then
            ok = rest_ok and not (full and check_tone and tone and not s[2]:find(tone, 1, true))
          elseif IS_SYLLABLE[head] then
            ok = false -- 自己就是一個音，等輪到它再說
          elseif typing then
            ok = true
          else -- 只指定聲母，後面照舊
            ok = length == 1 and #s[1] <= n and s[1]:find("^" .. table.concat(class, "", 1, #s[1]) .. "$") ~= nil
          end
          if ok and not seen[head] then
            seen[head] = true
            out[#out + 1] = to_symbols(head)
          end
        end
      end
    end
    return out
  end

  -- 只按一顆鍵：照鍵上印的順序
  if #run == 1 and not tone and class[1]:sub(1, 1) == "[" then
    local out = {}
    for c in class[1]:gmatch("%a") do out[#out + 1] = to_symbols(c) end
    return out
  end

  local out = collect(true)
  if #out == 0 then out = collect(false) end
  return out
end

local function refresh(ctx, env)
  if env.busy then return end
  local list = ""
  if not ctx:get_option("ascii_mode") then
    local _, text = unselected(ctx, env)
    if text then list = table.concat(readings(text, env.engine.schema.schema_id), " ") end
  end
  if list ~= env.sent then
    env.sent = list
    ctx:set_property("t9_readings", list)
  end
end

local function pick_reading(ctx, env)
  local reading = ctx:get_property("t9_pick")
  local start, text = unselected(ctx, env)
  if reading == "" or not start or not (" " .. env.sent .. " "):find(" " .. reading .. " ", 1, true) then return end
  local now = to_code(reading)
  local was = text:sub(1, #now)
  -- 後面還有別的音：中間隔開，才不會又被併成同一個音
  if IS_SYLLABLE[now] and text:find("^[a-zA-V]", #now + 1) then now = now .. DELIMITER end
  env.pick = { start = start, now = now, was = was, fresh = true }
  ctx.input = ctx.input:sub(1, start) .. now .. text:sub(#was + 1)
end

-- 倒退鍵：剛從左排選的先取消；刪到隔開的地方時一起刪掉
local function backspace(ctx, env)
  local pick = env.pick
  if pick and pick.fresh and ctx.input:sub(pick.start + 1, pick.start + #pick.now) == pick.now then
    env.pick = nil
    ctx.input = ctx.input:sub(1, pick.start) .. pick.was .. ctx.input:sub(pick.start + #pick.now + 1)
    return kAccepted
  end
  if ctx.caret_pos == #ctx.input and ctx.input:find(DELIMITER .. ".$") then
    ctx:pop_input(2)
    return kAccepted
  end
  return kNoop
end

local function processor(key, env)
  local ctx = env.engine.context
  local name = key:repr()
  if name == "BackSpace" and ctx:is_composing() then
    local result = backspace(ctx, env)
    if env.pick then env.pick.fresh = false end
    return result
  end
  if env.pick and not key:release() then env.pick.fresh = false end
  if name ~= "F12" and name ~= "F11" and name ~= "space" then return kNoop end
  if ctx:get_option("ascii_mode") then return kNoop end
  if name == "space" then
    return ctx:is_composing() and first_tone(ctx, env.engine.schema.schema_id) or kNoop
  end
  if ctx:is_composing() then
    if name == "F12" then cycle_tone(ctx) else ctx:clear() end
  end
  return kAccepted -- 還沒打注音時按了也不做事，不會傳給 App
end

local function init(env)
  local ctx = env.engine.context
  env.sent = ""
  env.on_update = ctx.update_notifier:connect(function(c) refresh(c, env) end)
  env.on_select = ctx.select_notifier:connect(function(c) refresh(c, env) end) -- 選了前面幾個字
  env.on_property = ctx.property_update_notifier:connect(function(c, name)
    if name == "t9_pick" then pick_reading(c, env) end
  end)
end

local function fini(env)
  env.on_update:disconnect()
  env.on_select:disconnect()
  env.on_property:disconnect()
end

return { init = init, func = processor, fini = fini }
