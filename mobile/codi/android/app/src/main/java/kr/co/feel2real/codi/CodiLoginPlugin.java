package kr.co.feel2real.codi;

import android.os.CancellationSignal;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.kakao.sdk.auth.model.OAuthToken;
import com.kakao.sdk.common.KakaoSdk;
import com.kakao.sdk.user.UserApiClient;
import java.util.concurrent.Executors;
import kotlin.Unit;

/**
 * 휴대폰 기본 로그인(원장 2026-12-16: 크롬 왕복을 없앤다). 확인값(구글 ID 토큰·카카오 토큰)만 화면에 돌려주고,
 * 화면이 같은 웹 화면에서 /auth/app-login/native 로 보내 로그인한다(홈페이지와 같은 계정 찾기). 토큰은 저장하지 않는다.
 */
@CapacitorPlugin(name = "CodiLogin")
public class CodiLoginPlugin extends Plugin {
    private String kakaoKey;

    @PluginMethod
    public void google(PluginCall call) {
        String clientId = call.getString("clientId", "");
        if (clientId == null || clientId.isBlank()) {
            call.reject("구글 로그인 준비가 안 됐어요.", NativeLogin.UNAVAILABLE);
            return;
        }
        GetGoogleIdOption option = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build();
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CredentialManager.create(getContext()).getCredentialAsync(getActivity(), request, new CancellationSignal(),
                Executors.newSingleThreadExecutor(), new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        Credential credential = response.getCredential();
                        if (credential instanceof CustomCredential custom
                                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(custom.getType())) {
                            try {
                                String token = GoogleIdTokenCredential.createFrom(custom.getData()).getIdToken();
                                JSObject out = new JSObject();
                                out.put("token", token);
                                call.resolve(out);
                                return;
                            } catch (RuntimeException ignored) {
                                // 아래에서 실패로 알린다.
                            }
                        }
                        call.reject("구글 로그인 결과를 읽지 못했어요.", NativeLogin.FAILED);
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        call.reject("구글 로그인을 마치지 못했어요.", NativeLogin.errorCode(e.getClass().getSimpleName() + " " + e.getType()));
                    }
                });
    }

    @PluginMethod
    public void kakao(PluginCall call) {
        String appKey = call.getString("appKey", "");
        boolean talk;
        try {
            if (appKey != null && !appKey.isBlank() && !appKey.equals(kakaoKey)) {
                KakaoSdk.init(getContext(), appKey);
                kakaoKey = appKey;
            }
            talk = NativeLogin.kakaoTalk(kakaoKey != null && UserApiClient.getInstance().isKakaoTalkLoginAvailable(getContext()), kakaoKey);
        } catch (RuntimeException e) {
            talk = false;
        }
        if (!talk) {
            call.reject("카카오톡 로그인을 쓸 수 없어요.", NativeLogin.UNAVAILABLE);
            return;
        }
        UserApiClient.getInstance().loginWithKakaoTalk(getActivity(), (OAuthToken token, Throwable error) -> {
            if (token != null) {
                JSObject out = new JSObject();
                out.put("token", token.getAccessToken());
                call.resolve(out);
            } else {
                String name = error == null ? null : error.getClass().getSimpleName() + " " + error.getMessage();
                call.reject("카카오 로그인을 마치지 못했어요.", NativeLogin.errorCode(name));
            }
            return Unit.INSTANCE;
        });
    }
}
