-- group_test_damage.lua
-- Test module for group functionality - damage group

local randomizer = require("randomizer")

return {
    id = "damage_randomizer",
    name = "Damage Randomizer",
    description = "Randomizes entity damage",
    groups = { "damage", "stats" },
    defaultSeedOffset = 20,
    author = "Test Author",
    version = "0.1",

    execute = function(args)
        local entity = context.entity
        if entity == nil then
            error("No entity found in context")
        end

        -- Set damage to a specific value for testing
        entity:setDamage(75.5)

        return true
    end,
}
