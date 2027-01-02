-- 九鍵注音（修改版同文用）：沒在打字時，猜下一個詞。
--   一種是學來的：你接連打過的兩個詞會記在 t9_zhuyin_predict_user.txt，只留在手機上。
--   一種是現成的：t9_zhuyin_predict.txt，由語法模型整理出來的常見搭配。
-- 猜的詞放在候選列，點了才會送出；按任何鍵都會先收掉，不影響原本的打字。
--   App 用屬性 t9_predict 通知：「after:游標前面的字」重新猜，「off」收掉，也不記。
local kNoop = 2
local TAG = "t9_predict"
local OPTION = "prediction"
local MAX = 12        -- 最多列幾個
local KEEP = 4000     -- 最多記住幾組學來的搭配
local HAN = "^[\xE3-\xE9][\x80-\xBF][\x80-\xBF]"

local M = { list = {} }

-- ---------- 資料 ----------
local function path(name) return rime_api.get_user_data_dir() .. "/" .. name end

local data -- 整個檔案放在一個字串裡，要查時才找，不用先拆開
local function common(word)
  if not data then
    -- 跟著 App 來的那一份在共用資料夾；自己放一份在 rime-t9 就用自己的
    local file = io.open(path("t9_zhuyin_predict.txt"), "rb")
      or io.open(rime_api.get_shared_data_dir() .. "/t9_zhuyin_predict.txt", "rb")
    data = file and file:read("a"):gsub("\r\n", "\n") or ""
    if file then file:close() end
  end
  local _, at = data:find("\n" .. word .. "\t", 1, true)
  return at and data:match("^[^\n]*", at + 1) or ""
end

local USER_FILE = "t9_zhuyin_predict_user.txt"
local learned -- learned[前一個詞][下一個詞] = { 次數, 第幾筆 }
local serial = 0

local function add(before, after, times)
  serial = serial + 1
  local row = learned[before]
  if not row then row = {}; learned[before] = row end
  local old = row[after]
  row[after] = { (old and old[1] or 0) + times, serial }
end

local function load_learned()
  learned = {}
  local lines = 0
  local file = io.open(path(USER_FILE), "rb")
  if not file then return end
  for line in file:lines() do
    local before, after, times = line:match("^([^\t#]+)\t([^\t]+)\t(%d+)\r?$")
    if before then add(before, after, tonumber(times)); lines = lines + 1 end
  end
  file:close()
  if lines < KEEP * 2 then return end
  -- 記錄太長：同一組合併，只留最近用過的
  local all = {}
  for before, row in pairs(learned) do
    for after, n in pairs(row) do all[#all + 1] = { before, after, n[1], n[2] } end
  end
  table.sort(all, function(a, b) return a[4] > b[4] end)
  file = io.open(path(USER_FILE), "wb")
  if not file then return end
  for i = math.min(#all, KEEP), 1, -1 do file:write(all[i][1], "\t", all[i][2], "\t", all[i][3], "\n") end
  file:close()
  learned, serial = {}, 0
  for i = math.min(#all, KEEP), 1, -1 do add(all[i][1], all[i][2], all[i][3]) end
end

local function learn(pairs_)
  if #pairs_ == 0 then return end
  local file = io.open(path(USER_FILE), "ab")
  for _, p in ipairs(pairs_) do
    add(p[1], p[2], 1)
    if file then file:write(p[1], "\t", p[2], "\t1\n") end
  end
  if file then file:close() end
end

-- ---------- 猜 ----------
local function characters(text)
  local out = {}
  for c in text:gmatch("[%z\1-\127\xC2-\xF4][\x80-\xBF]*") do out[#out + 1] = c end
  return out
end

local function guess(text)
  local out, seen = {}, {}
  local function put(word)
    if #out < MAX and not seen[word] then seen[word] = true; out[#out + 1] = word end
  end
  local function from_learned(word)
    local row = learned[word]
    if not row then return end
    local list = {}
    for after, n in pairs(row) do list[#list + 1] = { after, n[1], n[2] } end
    -- 常用的在前；次數一樣就看最近
    table.sort(list, function(a, b) return a[2] > b[2] or a[2] == b[2] and a[3] > b[3] end)
    for i = 1, math.min(#list, 6) do put(list[i][1]) end
  end

  local chars = characters(text)
  if #chars == 0 then
    from_learned("$")
    for word in common("$"):gmatch("%S+") do put(word) end
    return out
  end
  local found = 0
  for length = math.min(4, #chars), 1, -1 do from_learned(table.concat(chars, "", #chars - length + 1)) end
  for length = math.min(4, #chars), 1, -1 do -- 先看長的詞，不夠再看短的
    local words = common(table.concat(chars, "", #chars - length + 1))
    if words ~= "" and (length > 1 or found == 0) then
      found = found + 1
      for word in words:gmatch("%S+") do put(word) end
    end
  end
  return out
end

-- ---------- 顯示和收掉 ----------
local function showing(ctx)
  local segment = ctx.composition:back()
  return segment and ctx.input == "" and segment:has_tag(TAG)
end

local function enabled(ctx)
  return ctx:get_option(OPTION) and not ctx:get_option("ascii_mode")
end

local function show(ctx, env)
  M.list = guess(env.text)
  if #M.list == 0 then return end
  local segment = Segment(0, 0)
  segment.tags = Set({ TAG, "placeholder" })
  env.busy = true
  ctx.composition:push_back(segment)
  ctx.caret_pos = 0 -- 讓引擎重新產生候選
  env.busy = false
end

local function hide(ctx, env)
  if not showing(ctx) then return end
  env.busy = true
  ctx:clear()
  env.busy = false
end

-- 這次送出的是哪些詞；整句的話照引擎斷的詞拆開
local function committed_words(ctx)
  local out = {}
  for _, segment in ipairs(ctx.composition:toSegmentation():get_segments()) do
    local cand = segment:get_selected_candidate()
    if cand then
      local genuine = cand:get_genuine()
      local sentence = genuine.type == "sentence" and genuine:to_sentence()
      if sentence then
        for _, entry in ipairs(sentence.entrys) do out[#out + 1] = entry.text end
      else
        out[#out + 1] = cand.text
      end
    end
  end
  return out
end

local function is_word(text)
  return text:find(HAN) ~= nil and not text:find("[%z\1-\127]") and #text <= 18
    and not text:find("^\xE3\x80[\x80-\x90]") and not text:find("^\xE3\x84")
end

local function on_commit(ctx, env)
  env.pending = false
  if env.off or not enabled(ctx) then env.text, env.last = "", nil; return end
  local new = {}
  for _, word in ipairs(committed_words(ctx)) do
    if is_word(word) then
      if env.last then new[#new + 1] = { env.last, word } end
      env.text, env.last = env.text .. word, word
    else -- 標點、英文、數字：從頭算起，也不記
      env.text, env.last = "", "$"
    end
  end
  learn(new)
  local chars = characters(env.text)
  env.text = table.concat(chars, "", math.max(1, #chars - 7))
  env.pending = true
end

local P = {}

function P.init(env)
  if not learned then load_learned() end
  local ctx = env.engine.context
  env.text, env.last = "", nil
  env.on_commit = ctx.commit_notifier:connect(function(c) on_commit(c, env) end)
  env.on_update = ctx.update_notifier:connect(function(c)
    if env.busy or not env.pending or c.input ~= "" or not c.composition:empty() then return end
    env.pending = false
    show(c, env)
  end)
  env.on_option = ctx.option_update_notifier:connect(function(c, name)
    if (name == OPTION or name == "ascii_mode") and not enabled(c) then hide(c, env) end
  end)
  env.on_property = ctx.property_update_notifier:connect(function(c, name)
    if name ~= TAG then return end
    local value = c:get_property(TAG)
    hide(c, env)
    env.off = value:sub(1, 6) ~= "after:" -- 密碼欄、無痕模式這類地方：不猜，也不記
    if env.off then env.text, env.last = "", nil; return end
    env.text = value:sub(7)
    if env.text == "" then env.last = "$"
    elseif env.last and env.text:sub(-#env.last) ~= env.last then env.last = nil end
    if enabled(c) and not c:is_composing() then show(c, env) end
  end)
end

function P.func(key, env)
  local ctx = env.engine.context
  if key:release() then return kNoop end
  hide(ctx, env)
  local name = key:repr()
  if not ctx:is_composing() and (name == "BackSpace" or name == "Return" or name == "space") then
    env.text, env.last = "", nil -- 前面的字改過了，接不上
  end
  return kNoop
end

function P.fini(env)
  env.on_commit:disconnect()
  env.on_update:disconnect()
  env.on_option:disconnect()
  env.on_property:disconnect()
end

local function translator(_, segment)
  if not segment:has_tag(TAG) then return end
  for _, word in ipairs(M.list) do yield(Candidate(TAG, segment._start, segment._end, word, "")) end
end

M.processor = P
M.translator = translator
return M
