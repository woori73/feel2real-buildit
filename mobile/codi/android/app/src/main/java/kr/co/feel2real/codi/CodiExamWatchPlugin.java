package kr.co.feel2real.codi;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.ParcelUuid;
import android.util.SparseArray;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 시험 감시 모드(원장 2026-12-19): 감독관 휴대폰의 코디 앱이 주변 와이파이·블루투스 신호를 한 번 읽어 돌려준다. 돌려주는 것은
 * 종류(핫스팟·공유기·숨김 / 스마트안경·기타)·신호 세기·짧은 표시값뿐이고 이름(SSID)·주소(MAC)는 보내지 않는다. 새로 나타났는지
 * 비교와 화면 표시는 /easy/exam-security/watch 화면이 한다. 판정하지 않고 「확인 필요」만 알린다.
 */
@CapacitorPlugin(name = "CodiExamWatch", permissions = {
    @Permission(strings = { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, alias = "location"),
    @Permission(strings = { Manifest.permission.BLUETOOTH_SCAN }, alias = "btscan"),
    @Permission(strings = { Manifest.permission.NEARBY_WIFI_DEVICES }, alias = "wifiscan")
})
public class CodiExamWatchPlugin extends Plugin {

    static final String PAGE = "/easy/exam-security/watch";
    private static final long BLE_MS = 6000;
    private final String salt = UUID.randomUUID().toString();

    private boolean trustedPage() {
        String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
        String url = bridge.getWebView().getUrl();
        return url != null && url.startsWith(origin + "/") && PAGE.equals(Uri.parse(url).getPath());
    }

    @PluginMethod
    public void scan(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            List<String> need = ExamWatch.neededAliases(Build.VERSION.SDK_INT);
            for (String alias : need)
                if (getPermissionState(alias) != PermissionState.GRANTED) {
                    requestPermissionForAliases(need.toArray(new String[0]), call, "afterPermission");
                    return;
                }
            new Thread(() -> scanNow(call), "codi-exam-watch").start();
        });
    }

    @PermissionCallback
    private void afterPermission(PluginCall call) {
        for (String alias : ExamWatch.neededAliases(Build.VERSION.SDK_INT))
            if (getPermissionState(alias) != PermissionState.GRANTED) {
                call.reject("주변 기기 찾기 권한을 허용해야 감시할 수 있어요.", "denied");
                return;
            }
        new Thread(() -> scanNow(call), "codi-exam-watch").start();
    }

    @SuppressWarnings("deprecation")
    @SuppressLint("MissingPermission")
    private void scanNow(PluginCall call) {
        JSObject result = new JSObject();
        Map<String, JSObject> ble = new LinkedHashMap<>();
        BluetoothLeScanner scanner = null;
        ScanCallback callback = null;
        try {
            BluetoothManager bm = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            boolean btOn = adapter != null && adapter.isEnabled();
            result.put("bluetoothOn", btOn);
            if (btOn) {
                scanner = adapter.getBluetoothLeScanner();
                callback = new ScanCallback() {
                    @Override
                    public void onScanResult(int type, ScanResult r) { keepBle(ble, r); }

                    @Override
                    public void onBatchScanResults(List<ScanResult> rs) { for (ScanResult r : rs) keepBle(ble, r); }
                };
                if (scanner != null)
                    scanner.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback);
            }
            WifiManager wifi = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            boolean wifiOn = wifi != null && wifi.isWifiEnabled();
            result.put("wifiOn", wifiOn);
            // 안드로이드는 앞 화면 앱도 2분에 4번만 새로 찾게 한다. 막히면 가장 최근 결과를 쓴다.
            boolean fresh = wifiOn && wifi.startScan();
            result.put("wifiFresh", fresh);
            Thread.sleep(BLE_MS);
            JSArray wifiList = new JSArray();
            if (wifiOn)
                for (android.net.wifi.ScanResult w : wifi.getScanResults()) {
                    JSObject item = new JSObject();
                    item.put("id", ExamWatch.anonId(salt, w.BSSID));
                    item.put("kind", ExamWatch.wifiKind(w.SSID));
                    item.put("rssi", w.level);
                    item.put("band", w.frequency >= 4900 ? "5G" : "2.4G");
                    wifiList.put(item);
                }
            result.put("wifi", wifiList);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failed) {
            result.put("error", failed.getClass().getSimpleName());
        } finally {
            if (scanner != null && callback != null)
                try { scanner.stopScan(callback); } catch (RuntimeException ignored) { /* 블루투스가 꺼졌으면 이미 멈춤 */ }
        }
        JSArray bleList = new JSArray();
        synchronized (ble) { for (JSObject item : ble.values()) bleList.put(item); }
        result.put("ble", bleList);
        result.put("at", System.currentTimeMillis());
        call.resolve(result);
    }

    private void keepBle(Map<String, JSObject> ble, ScanResult r) {
        if (r == null || r.getDevice() == null) return;
        List<Integer> companies = new ArrayList<>();
        List<String> services = new ArrayList<>();
        ScanRecord record = r.getScanRecord();
        if (record != null) {
            SparseArray<byte[]> data = record.getManufacturerSpecificData();
            if (data != null) for (int i = 0; i < data.size(); i++) companies.add(data.keyAt(i));
            List<ParcelUuid> uuids = record.getServiceUuids();
            if (uuids != null) for (ParcelUuid u : uuids) services.add(u.toString());
        }
        JSObject item = new JSObject();
        item.put("id", ExamWatch.anonId(salt, r.getDevice().getAddress()));
        item.put("kind", ExamWatch.bleKind(companies, services));
        item.put("rssi", r.getRssi());
        synchronized (ble) { ble.put(item.getString("id"), item); }
    }
}
