-- smss-rate-limit (platform-compose#02, SHARED-CORE 18.1): fixed-window rate limits per user AND
-- per MFI on one route. APISIX's limit-count allows one key per route, so both counters live here.
-- Identity comes from the bearer JWT already verified by openid-connect (higher priority, rewrite
-- phase): user = sub, MFI = mfi_id claim (callers without one, e.g. service accounts, share the
-- "platform" bucket). Over the limit: 429 problem+json with Retry-After (seconds to window end).
local core   = require("apisix.core")
local ngx    = ngx
local math   = math

local plugin_name = "smss-rate-limit"
local DICT = "smss-rate-limit"

local schema = {
    type = "object",
    properties = {
        user_count = { type = "integer", minimum = 1 },
        mfi_count = { type = "integer", minimum = 1 },
        time_window = { type = "integer", minimum = 1, default = 60 },
    },
    required = { "user_count", "mfi_count" },
}

local _M = {
    version = 0.1,
    priority = 1003,          -- access phase, just before limit-count (1002)
    name = plugin_name,
    schema = schema,
}

function _M.check_schema(conf)
    return core.schema.check(schema, conf)
end

local function jwt_claims(ctx)
    local auth = core.request.header(ctx, "Authorization")
    if not auth then return nil end
    local token = auth:match("^[Bb]earer%s+(.+)$")
    if not token then return nil end
    local payload = token:match("^[^.]+%.([^.]+)%.")
    if not payload then return nil end
    payload = payload:gsub("-", "+"):gsub("_", "/")
    local pad = #payload % 4
    if pad > 0 then payload = payload .. string.rep("=", 4 - pad) end
    local raw = ngx.decode_base64(payload)
    if not raw then return nil end
    return core.json.decode(raw)
end

local function hit(dict, key, limit, window, now)
    local slot = math.floor(now / window)
    local count, err = dict:incr(key .. ":" .. slot, 1, 0, window)
    if not count then
        core.log.error("smss-rate-limit: shared dict incr failed: ", err)
        return true -- fail open on internal error; services still enforce their own controls
    end
    return count <= limit
end

function _M.access(conf, ctx)
    local dict = ngx.shared[DICT]
    if not dict then
        core.log.error("smss-rate-limit: lua_shared_dict ", DICT, " missing")
        return
    end
    local claims = jwt_claims(ctx) or {}
    local user = claims.sub or claims.azp or core.request.get_remote_client_ip(ctx)
    local mfi = claims.mfi_id or "platform"
    local window = conf.time_window
    local now = ngx.time()

    local user_ok = hit(dict, "u:" .. user, conf.user_count, window, now)
    local mfi_ok = hit(dict, "m:" .. mfi, conf.mfi_count, window, now)
    if user_ok and mfi_ok then return end

    local retry_after = window - (now % window)
    local scope = user_ok and "MFI" or "user"
    core.response.set_header("Retry-After", tostring(retry_after))
    core.response.set_header("Content-Type", "application/problem+json")
    return 429, core.json.encode({
        type = "about:blank",
        title = "Too Many Requests",
        status = 429,
        code = "RATE_LIMITED",
        detail = "Rate limit per " .. scope .. " exceeded; retry after " .. retry_after .. " s",
    })
end

return _M
