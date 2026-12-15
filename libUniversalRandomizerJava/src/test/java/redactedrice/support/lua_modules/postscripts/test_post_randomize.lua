-- Test helper postscript that should run once per randomize batch
return {
    id = "test_post_randomize",
    name = "Test Post Randomize Script",
    description = "Marks that post-randomize scripts executed for tests",
    when = "randomize",
    author = "Test Author",
    version = "0.1",

    execute = function()
        return "post_randomize_ran"
    end,
}
