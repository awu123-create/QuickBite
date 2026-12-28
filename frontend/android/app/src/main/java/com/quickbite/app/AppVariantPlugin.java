package com.quickbite.app;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "AppVariant")
public class AppVariantPlugin extends Plugin {

    @PluginMethod
    public void getRole(PluginCall call) {
        JSObject result = new JSObject();
        result.put("role", BuildConfig.FLAVOR);
        call.resolve(result);
    }
}
