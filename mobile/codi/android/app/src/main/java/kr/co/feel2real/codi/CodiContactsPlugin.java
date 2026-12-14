package kr.co.feel2real.codi;

import android.Manifest;
import android.content.ContentResolver;
import android.database.Cursor;
import android.provider.ContactsContract;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Web → native: 「연락처 불러오기」. After the in-app consent screen, reads the phone's address book
 * (name + phone numbers) and hands it to the Codi page only. Nothing is sent from here; the page hashes
 * numbers before any network call.
 */
@CapacitorPlugin(name = "CodiContacts", permissions = @Permission(strings = { Manifest.permission.READ_CONTACTS }, alias = "contacts"))
public class CodiContactsPlugin extends Plugin {

    @PluginMethod
    public void list(PluginCall call) {
        if (getPermissionState("contacts") != PermissionState.GRANTED) {
            requestPermissionForAlias("contacts", call, "afterPermission");
            return;
        }
        resolveContacts(call);
    }

    @PermissionCallback
    private void afterPermission(PluginCall call) {
        if (getPermissionState("contacts") == PermissionState.GRANTED) resolveContacts(call);
        else call.reject("연락처 권한이 없어 불러오지 못했습니다.", "denied");
    }

    private void resolveContacts(PluginCall call) {
        Map<String, JSObject> byId = new LinkedHashMap<>();
        Map<String, Set<String>> phones = new LinkedHashMap<>();
        ContentResolver resolver = getContext().getContentResolver();
        String[] columns = {
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        };
        try (Cursor cursor = resolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, columns, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")) {
            while (cursor != null && cursor.moveToNext()) {
                String id = cursor.getString(0), name = cursor.getString(1), number = cursor.getString(2);
                if (id == null || number == null) continue;
                byId.computeIfAbsent(id, key -> { JSObject contact = new JSObject(); contact.put("name", name == null ? "" : name); return contact; });
                phones.computeIfAbsent(id, key -> new LinkedHashSet<>()).add(number);
            }
        } catch (SecurityException e) {
            call.reject("연락처 권한이 없어 불러오지 못했습니다.", "denied");
            return;
        }
        JSArray contacts = new JSArray();
        for (Map.Entry<String, JSObject> entry : byId.entrySet()) {
            JSArray numbers = new JSArray();
            for (String number : phones.get(entry.getKey())) numbers.put(number);
            entry.getValue().put("phones", numbers);
            contacts.put(entry.getValue());
        }
        JSObject result = new JSObject();
        result.put("contacts", contacts);
        call.resolve(result);
    }
}
