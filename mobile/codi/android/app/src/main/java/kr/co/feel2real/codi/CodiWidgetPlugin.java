package kr.co.feel2real.codi;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Web → native: 「코디 위젯 만들어 줘」 asks the launcher to pin the Codi widget. */
@CapacitorPlugin(name = "CodiWidget")
public class CodiWidgetPlugin extends Plugin {

    @PluginMethod
    public void isSupported(PluginCall call) {
        JSObject result = new JSObject();
        result.put("supported", pinSupported(getContext()));
        result.put("placed", placedCount(getContext()) > 0);
        call.resolve(result);
    }

    @PluginMethod
    public void requestPin(PluginCall call) {
        Context context = getContext();
        JSObject result = new JSObject();
        if (placedCount(context) > 0) {
            CodiWidgetProvider.refreshAll(context);
            result.put("status", "already");
        } else if (!pinSupported(context)) {
            result.put("status", "unsupported");
        } else {
            // The launcher shows its own confirm sheet; once placed, the system sends the first onUpdate.
            AppWidgetManager manager = context.getSystemService(AppWidgetManager.class);
            ComponentName widget = new ComponentName(context, CodiWidgetProvider.class);
            result.put("status", manager.requestPinAppWidget(widget, null, null) ? "requested" : "unsupported");
        }
        call.resolve(result);
    }

    @PluginMethod
    public void refresh(PluginCall call) {
        CodiWidgetProvider.refreshAll(getContext());
        call.resolve();
    }

    private static boolean pinSupported(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        AppWidgetManager manager = context.getSystemService(AppWidgetManager.class);
        return manager != null && manager.isRequestPinAppWidgetSupported();
    }

    private static int placedCount(Context context) {
        return AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, CodiWidgetProvider.class)).length;
    }
}
