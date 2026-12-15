-- Example module 1: Shuffle HP values using consumable pool
-- Takes HP values from original entities and randomly assigns them to modified entities

local randomizer = require("randomizer")

return {
    id = "01_shuffle_health_pool",
    name = "01_shuffle_health_pool",
    description = "Pulls HP values from original entities and randomly assigns them using an exhausting pool",
    groups = { "players", "health" },
    author = "Redacted Rice",
    version = "1.0.0",

    requires = {
        ExampleApp = "1.0.0",
    },
    defaultSeedOffset = 10,

    execute = function()
        local entitiesOriginal = context.entitiesOriginal
        local entitiesModified = context.entitiesModified

        -- Create consumable pool by extracting health values
        local healthPool = randomizer.list(entitiesOriginal):select("getHealth")

        -- Randomize modified entities' health using the consumable pool
        local setter = function(entity, value)
            entity:setHealth(value)
        end
        randomizer.randomize(entitiesModified, healthPool, setter, {
            consumesSelected = true,
        })
    end,
}
