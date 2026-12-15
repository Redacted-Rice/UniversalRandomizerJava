-- Test helper prescript that should run once per randomize batch
return {
    id = "test_pre_randomize",
    name = "Test Pre Randomize Script",
    description = "Marks that pre-randomize scripts executed for tests",
    when = "randomize",
    author = "Test Author",
    version = "0.1",

    execute = function()
        -- returning a value makes it easy to see the result from Java
        return "pre_randomize_ran"
    end,
}
