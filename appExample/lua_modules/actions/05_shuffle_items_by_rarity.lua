-- Example module 5: Shuffle all item stats within same rarity using grouped randomization
-- Creates stat tuples grouped by rarity, then shuffles entire stat sets together

local randomizer = require("randomizer")

return {
    id = "05_shuffle_items_by_rarity",
    name = "05_shuffle_items_by_rarity",
    description = "Shuffles all item stat tuples within the same rarity using grouped consumable pools",
    groups = { "utils", "attackBonus", "defenseBonus", "healthBonus", "speedBonus" },
    author = "Redacted Rice",
    version = "1.0.0",

    requires = {
        ExampleApp = "1.0.0",
    },

    execute = function()
        local itemsOriginal = context.itemsOriginal
        local itemsModified = context.itemsModified

        -- Create grouped pool of stat tuples by rarity from original items
        local statTuplesPool = randomizer.groupFromField(itemsOriginal, "rarity", function(item)
            return {
                attack = item.attackBonus,
                defense = item.defenseBonus,
                health = item.healthBonus,
                speed = item.speedBonus,
            }
        end)

        -- Setter function that applies all stats from the tuple
        local setter = function(item, tuple)
            item.attackBonus = tuple.attack
            item.defenseBonus = tuple.defense
            item.healthBonus = tuple.health
            item.speedBonus = tuple.speed
        end

        -- Shuffle all stats together within rarity groups
        randomizer.randomize(itemsModified, statTuplesPool, "rarity", setter, {
            consumesSelected = true,
        })
    end,
}
