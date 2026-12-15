-- Read FlagEnum from global context while the module file loads (before onLoad).

if context.FlagEnum == nil then
    error("FlagEnum must be on shared context before module load")
end

return {
    id = "parse_time_shared_enum",
    name = "Parse Time Shared Enum",
    description = "Ensures shared enums are visible during module file load",
    groups = { "test", "context" },
    author = "Test Author",
    version = "0.1",

    execute = function()
        return context.FlagEnum.ENABLED
    end,
}
