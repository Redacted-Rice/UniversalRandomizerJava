return {
    id = "onload_failure",
    name = "OnLoad Failure",
    description = "Fails during onLoad for loadModules tests",
    groups = { "test" },
    author = "Test Author",
    version = "0.1",

    onLoad = function()
        error("onLoad intentionally failed")
    end,

    execute = function()
        return true
    end,
}
