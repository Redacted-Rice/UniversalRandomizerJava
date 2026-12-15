-- Example module 2: Randomize entity types
-- Assigns random entity types from the registered EntityType enum

local randomizer = require("randomizer")

return {
    id = "02_randomize_entity_types",
    name = "02_randomize_entity_types",
    description = "Randomizes entity types using the registered enum",
    groups = { "players", "type" },
    author = "Redacted Rice",
    version = "1.0.0",

    requires = {
        ExampleApp = "0.5.0",
    },
    defaultSeedOffset = 20,

    execute = function()
        local entitiesModified = context.entitiesModified
        local EE_EntityTypes = context.EE_EntityTypes

        -- Randomize types using non-consumable pool
        local setter = function(entity, enumValue)
            entity:setType(enumValue)
        end
        randomizer.randomize(entitiesModified, EE_EntityTypes, setter)
    end,
}
