package redactedrice.randomizer.lua;

import redactedrice.randomizer.context.JavaContext;
import redactedrice.randomizer.utils.Logger;
import redactedrice.randomizer.utils.IssueTracker;
import redactedrice.randomizer.utils.LuaJavaConverter;
import redactedrice.randomizer.lua.sandbox.LuaSandbox;

import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.OneArgFunction;

import java.util.*;

// runs lua modules with the given context and arguments
public class ModuleExecutor {
    public static final String EXECUTION_CONTEXT_GLOBAL = "context";

    LuaSandbox sandbox;
    List<ExecutionResult> results;
    ModuleArgumentValidator argumentValidator;

    public ModuleExecutor(LuaSandbox sandbox) {
        if (sandbox == null) {
            throw new IllegalArgumentException("Sandbox cannot be null");
        }
        this.sandbox = sandbox;
        this.results = new ArrayList<>();
        this.argumentValidator = new ModuleArgumentValidator();
    }

    public void executeOnLoad(Module module, JavaContext javaContext) {
        if (module == null) {
            throw new IllegalArgumentException("Module cannot be null");
        }
        if (!module.hasOnLoad()) {
            throw new IllegalArgumentException("Module has no onLoad function");
        }
        if (javaContext == null) {
            throw new IllegalArgumentException("Java context cannot be null");
        }

        String moduleName = module.getName();
        String previousModuleName = Logger.getCurrentModuleName();
        IssueTracker.snapshot();
        Logger.setCurrentModuleName(moduleName);
        try {
            invokeWithTraceback(javaContext, module.getOnLoadFunction(), null);
        } catch (LuaError e) {
            String errorMsg = ExecutionErrorFormatter.formatLuaError(module, e);
            IssueTracker.addError(errorMsg);
        } catch (Exception e) {
            e.printStackTrace();
            String errorMsg = ExecutionErrorFormatter.formatJavaError(module, e);
            IssueTracker.addError(errorMsg);
        } finally {
            IssueTracker.logDeltaSummary("onLoad '" + moduleName + "'");
            IssueTracker.clearSnapshot();
            Logger.setCurrentModuleName(previousModuleName);
        }
    }

    private ExecutionResult executeModule(ExecutionRequest request, Module metadata,
            JavaContext executionContext, int baseSeed) {
        if (metadata == null) {
            throw new IllegalArgumentException("Module metadata cannot be null");
        }
        if (request == null) {
            throw new IllegalArgumentException("ExecutionRequest cannot be null");
        }

        boolean usesSeed = metadata.isSeeded();
        int seedUsed = 0;
        int absoluteSeed = 0;
        if (usesSeed) {
            absoluteSeed = request.resolveAbsoluteSeed(baseSeed);
            seedUsed = absoluteSeed;
        }

        String moduleName = metadata.getName();
        String previousModuleName = Logger.getCurrentModuleName();
        ExecutionResult execResult = null;
        IssueTracker.snapshot();

        Logger.setCurrentModuleName(moduleName);
        try {
            // validate and convert arguements using enum context from javacontext
            Map<String, Object> validatedArgs = argumentValidator.validate(metadata,
                    request.getArguments(), executionContext);

            ExecutionErrorFormatter.logExecutionInfo(moduleName, validatedArgs, null, null,
                    metadata, baseSeed, absoluteSeed, request);

            if (usesSeed) {
                setSeedInLua(absoluteSeed);
            }
            LuaTable argsTable = toLuaTable(validatedArgs);

            // Execute and return the results
            LuaValue result = executeWithTraceback(metadata, executionContext, argsTable);
            execResult = ExecutionResult.success(request, seedUsed, result);
        } catch (LuaError e) {
            String errorMsg = ExecutionErrorFormatter.formatLuaError(metadata, e);
            IssueTracker.addError(errorMsg);
            execResult = ExecutionResult.failure(request, seedUsed, errorMsg);
        } catch (Exception e) {
            e.printStackTrace();
            String errorMsg = ExecutionErrorFormatter.formatJavaError(metadata, e);
            IssueTracker.addError(errorMsg);
            execResult = ExecutionResult.failure(request, seedUsed, errorMsg);
        } finally {
            if (!IssueTracker.logDeltaSummary("Module '" + moduleName + "'")
                    && execResult != null && execResult.isSuccess()) {
                Logger.info("Finished execution of '" + moduleName + "'");
            }
            IssueTracker.clearSnapshot();
            // Always set the module name back to support recursive calls
            Logger.setCurrentModuleName(previousModuleName);
        }
        results.add(execResult);
        return execResult;
    }

    // Pre/post scripts intentionally omit arguments and seed handling
    private ExecutionResult executeLuaScript(Module script, JavaContext executionContext,
            String scriptTiming, String scriptWhen, String executionModuleName) {
        if (script == null) {
            throw new IllegalArgumentException("Script metadata cannot be null");
        }
        if (scriptTiming == null || scriptWhen == null) {
            throw new IllegalArgumentException("Script timing and when cannot be null");
        }

        ExecutionRequest request = ExecutionRequest.forScript(script);
        String moduleName = script.getName();
        String previousModuleName = Logger.getCurrentModuleName();
        ExecutionResult execResult = null;
        IssueTracker.snapshot();

        Logger.setCurrentModuleName(moduleName);
        try {
            if (executionModuleName != null) {
                executionContext.setExecutionModuleName(executionModuleName);
            }

            ExecutionErrorFormatter.logExecutionInfo(moduleName, Map.of(), scriptTiming,
                    scriptWhen, script, request);

            LuaTable argsTable = new LuaTable();
            LuaValue result = executeWithTraceback(script, executionContext, argsTable);
            execResult = ExecutionResult.scriptSuccess(request, result);
        } catch (LuaError e) {
            String errorMsg = ExecutionErrorFormatter.formatLuaError(script, e);
            IssueTracker.addError(errorMsg);
            execResult = ExecutionResult.scriptFailure(request, errorMsg);
        } catch (Exception e) {
            e.printStackTrace();
            String errorMsg = ExecutionErrorFormatter.formatJavaError(script, e);
            IssueTracker.addError(errorMsg);
            execResult = ExecutionResult.scriptFailure(request, errorMsg);
        } finally {
            if (executionModuleName != null) {
                executionContext.clearExecutionModuleName();
            }
            IssueTracker.logDeltaSummary("Script '" + moduleName + "'");
            IssueTracker.clearSnapshot();

            // Always set the module name back to support recursive calls
            Logger.setCurrentModuleName(previousModuleName);
        }
        results.add(execResult);
        return execResult;
    }

    public ExecutionResult executeModule(Module metadata, JavaContext executionContext,
            List<Module> preModuleScripts, List<Module> postModuleScripts, ExecutionRequest request,
            int baseSeed) {

        // Execute pre module script(s)
        if (preModuleScripts != null) {
            for (Module script : preModuleScripts) {
                try {
                    executeLuaScript(script, executionContext, ModuleRegistry.SCRIPT_TIMING_PRE,
                            ModuleRegistry.SCRIPT_WHEN_MODULE, null);
                } catch (Exception e) {
                    Logger.error("Error executing pre module script '" + script.getName() + "': "
                            + e.getMessage());
                }
            }
        }

        // Execute the module
        ExecutionResult result = executeModule(request, metadata, executionContext, baseSeed);
        String executedModuleName = metadata.getName();

        // Execute post module script(s)
        if (postModuleScripts != null) {
            for (Module script : postModuleScripts) {
                try {
                    executeLuaScript(script, executionContext, ModuleRegistry.SCRIPT_TIMING_POST,
                            ModuleRegistry.SCRIPT_WHEN_MODULE, executedModuleName);
                } catch (Exception e) {
                    Logger.error("Error executing post module script '" + script.getName() + "': "
                            + e.getMessage());
                }
            }
        }

        return result;
    }

    public void publishExecutionContext(JavaContext javaContext) {
        if (javaContext == null) {
            throw new IllegalArgumentException("Java context cannot be null");
        }
        sandbox.set(EXECUTION_CONTEXT_GLOBAL, javaContext.toLuaTable());
    }

    private LuaValue executeWithTraceback(Module metadata, JavaContext executionContext,
            LuaTable argsTable) {
        return invokeWithTraceback(executionContext, metadata.getExecuteFunction(), argsTable);
    }

    // onLoad and execute both publish context and run through the same xpcall path
    // when available
    private LuaValue invokeWithTraceback(JavaContext executionContext, LuaValue function,
            LuaTable argsTable) {
        publishExecutionContext(executionContext);
        try {
            // get xpcall and debug table from lua sandbox
            LuaValue xpcall = sandbox.getGlobals().get("xpcall");
            LuaValue debug = sandbox.getGlobals().get("debug");

            // check if theyre available so we can use them
            if (!xpcall.isnil() && !debug.isnil() && debug.istable()) {
                LuaValue traceback = debug.get("traceback");
                if (!traceback.isnil()) {
                    // use xpcall wrapper to get better stack traces on errors
                    return invokeWithXpcall(function, argsTable, xpcall, traceback);
                }
            }
        } catch (Exception e) {
            // if setup fails just run without xpcall
        }

        // run without traceback if xpcall isnt available
        if (argsTable != null) {
            return function.call(argsTable);
        }
        return function.call();
    }

    private LuaValue invokeWithXpcall(LuaValue function, LuaTable argsTable, LuaValue xpcall,
            LuaValue traceback) {
        // make an error handler that captures the full stack trace
        // the 2 skips the error handler and xpcall frames
        LuaValue errorHandler = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue err) {
                return traceback.call(err, LuaValue.valueOf(2));
            }
        };

        // call the lua function through xpcall so we catch errors
        LuaValue[] xpcallArgs;
        if (argsTable != null) {
            xpcallArgs = new LuaValue[] { function, errorHandler, argsTable };
        } else {
            xpcallArgs = new LuaValue[] { function, errorHandler };
        }
        Varargs result = xpcall.invoke(xpcallArgs);

        // first return is success boolean
        if (!result.arg1().checkboolean()) {
            // failed so second return is the error message with stack trace
            LuaValue errorMsg = result.arg(2);
            throw new LuaError(errorMsg.tojstring());
        }

        // success so second return is the actual result
        return result.arg(2);
    }

    private void setSeedInLua(int seed) {
        try {
            // load the randomizer module
            LuaValue randomizer = sandbox.getGlobals().get("require").call(LuaValue.valueOf("randomizer"));
            // set the seed for random number generation
            randomizer.get("setSeed").call(LuaValue.valueOf(seed));
        } catch (Exception e) {
            // if this fails just warn and keep going
            System.err.println(
                    "[ModuleExecutor] Warning: Could not set seed in Lua: " + e.getMessage());
        }
    }

    public void executeScripts(List<Module> scripts, JavaContext executionContext, String scriptTiming,
            String scriptWhen) {
        if (scripts != null) {
            for (Module script : scripts) {
                try {
                    executeLuaScript(script, executionContext, scriptTiming, scriptWhen, null);
                } catch (Exception e) {
                    Logger.error(
                            "Error executing script '" + script.getName() + "': " + e.getMessage());
                }
            }
        }
    }

    // Execute multiple modules with pre/post module scripts for each
    public List<ExecutionResult> executeModules(List<ExecutionRequest> requests,
            ModuleRegistry moduleRegistry, JavaContext executionContext, List<Module> preModuleScripts,
            List<Module> postModuleScripts, int baseSeed) {
        List<ExecutionResult> execResults = new ArrayList<>();

        for (ExecutionRequest request : requests) {
            // Look up the module metadata from the registry
            Module module = moduleRegistry.getModule(request.getModuleId());
            if (module == null) {
                String errorMsg = "Module not found: " + request.getModuleId();
                IssueTracker.addError(errorMsg);
                int seedUsed = request.usesSeed() ? request.resolveAbsoluteSeed(baseSeed) : 0;
                ExecutionResult errorResult = ExecutionResult.failure(request, seedUsed, errorMsg);
                execResults.add(errorResult);
                continue;
            }

            // Execute the module with the request (seed is resolved from metadata if
            // needed)
            ExecutionResult result = executeModule(module, executionContext, preModuleScripts,
                    postModuleScripts, request, baseSeed);
            execResults.add(result);
        }

        return execResults;
    }

    public List<ExecutionResult> getResults() {
        return new ArrayList<>(results);
    }

    public void clearResults() {
        results.clear();
    }

    private static LuaTable toLuaTable(Map<String, Object> arguments) {
        LuaTable table = new LuaTable();

        if (arguments != null) {
            for (Map.Entry<String, Object> entry : arguments.entrySet()) {
                LuaValue luaValue = LuaJavaConverter.javaToLua(entry.getValue());
                table.set(entry.getKey(), luaValue);
            }
        }

        return table;
    }
}
