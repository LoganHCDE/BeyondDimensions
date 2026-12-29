package com.wintercogs.beyonddimensions.integration;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Integration modules registered by mods. Addons can register in their own fabric.mod.json:
 * <pre>{@code
 * "custom": {
 *   "beyonddimensions:integrations": [ { "mod": "target mod", "requires": ["additional required mods"], "class": "class implementing IIntegrationModule" } ],
 *   "beyonddimensions:client_integrations": [ ... ]
 * }
 * }</pre>
 * Only class names are read here; the corresponding class is not loaded when the target mod is absent.
 */
public final class ModuleRegistry
{
    private static final String COMMON = "beyonddimensions:integrations";
    private static final String CLIENT = "beyonddimensions:client_integrations";

    private ModuleRegistry()
    {
    }

    public static List<ModuleSpec> commonModules()
    {
        return read(COMMON);
    }

    public static List<ModuleSpec> clientModules()
    {
        return read(CLIENT);
    }

    private static List<ModuleSpec> read(String key)
    {
        Map<String, ModuleSpec> modules = new LinkedHashMap<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods())
        {
            CustomValue value = mod.getMetadata().getCustomValue(key);
            if (value == null)
                continue;
            try
            {
                for (CustomValue entry : value.getAsArray())
                {
                    ModuleSpec spec = parse(entry.getAsObject());
                    modules.putIfAbsent(spec.implClassName(), spec);
                }
            }
            catch (RuntimeException e)
            {
                BeyondDimensions.LOGGER.warn("Ignoring invalid integration modules in {} of mod {}", key, mod.getMetadata().getId(), e);
            }
        }
        BeyondDimensions.LOGGER.info("Discovered {} modules in {}", modules.size(), key);
        return List.copyOf(modules.values());
    }

    private static ModuleSpec parse(CustomValue.CvObject entry)
    {
        List<String> requires = new ArrayList<>();
        if (entry.containsKey("requires"))
            entry.get("requires").getAsArray().forEach(required -> requires.add(required.getAsString()));
        return new ModuleSpec(entry.get("mod").getAsString(), requires, entry.get("class").getAsString());
    }
}
