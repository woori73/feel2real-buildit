"""토익 듣기의 네 나라 발음(M-Au, M-Cn, W-Am, W-Br). 엔진은 Chatterbox Turbo ONNX(MIT), 기준 목소리는 VCTK 말뭉치(CC BY 4.0).

받을 파일과 화자는 README.md. <폴더>에 모델과 <나라>.wav를 둔다. CPU로 실시간쯤 걸린다.
"""
import os

SPEAKERS = {"M-Au": "p326", "M-Cn": "p302", "W-Am": "p294", "W-Br": "p228"}
START, STOP, SILENCE = 6561, 6562, 4299


def pick(logits, seen, rng, temp=0.7, topk=200, top_p=0.95, repeat=1.2):
    """이미 나온 소리 조각은 점수를 낮추고, 점수가 높은 것 가운데서 하나를 뽑는다."""
    import numpy as np
    l = np.array(logits, dtype=float)
    u = np.unique(seen)
    l[u] = np.where(l[u] < 0, l[u] * repeat, l[u] / repeat)
    k = np.argsort(-l)[:topk]
    p = np.exp((l[k] - l[k[0]]) / temp)
    p /= p.sum()
    n = int(np.searchsorted(np.cumsum(p), top_p)) + 1
    return int(rng.choice(k[:n], p=p[:n] / p[:n].sum()))


class Accents:
    sample_rate = 24000

    def __init__(self, folder, threads):
        import numpy as np, onnx, onnxruntime as ort, soundfile as sf
        from tokenizers import Tokenizer
        fast = os.path.join(folder, "language_model_fast.onnx")
        if not os.path.exists(fast):  # 8비트 곱셈을 정수로 하게 해 CPU에서 10배쯤 빨라진다
            m = onnx.load(os.path.join(folder, "language_model_quantized.onnx"), load_external_data=False)
            for n in m.graph.node:
                if n.op_type == "MatMulNBits":
                    n.attribute.append(onnx.helper.make_attribute("accuracy_level", 4))
            onnx.save(m, fast)
        o = ort.SessionOptions()
        o.intra_op_num_threads = threads
        load = lambda n: ort.InferenceSession(os.path.join(folder, n + ".onnx"), o, providers=["CPUExecutionProvider"])
        self.emb, self.lm, self.dec = load("embed_tokens"), load("language_model_fast"), load("conditional_decoder")
        self.tok = Tokenizer.from_file(os.path.join(folder, "tokenizer.json"))
        enc, self.ref = load("speech_encoder"), {}
        for v in SPEAKERS:
            y, sr = sf.read(os.path.join(folder, v + ".wav"), always_2d=True)
            t = np.arange(0, len(y), sr / self.sample_rate)
            x = np.interp(t, np.arange(len(y)), y[:, 0]).astype("float32")
            self.ref[v] = enc.run(None, {"audio_values": x[None]})

    def say(self, text, voice, seed=0):
        import numpy as np
        cond, prompt, spk, feat = self.ref[voice]
        rng = np.random.default_rng(seed)
        ids, out = np.array([self.tok.encode(text).ids], dtype=np.int64), [START]
        for i in range(1000):
            e = self.emb.run(None, {"input_ids": ids})[0]
            if i == 0:
                e = np.concatenate((cond, e), 1)
                past = {k.name: np.zeros([1, 16, 0, 64], np.float32) for k in self.lm.get_inputs() if "past_key_values" in k.name}
                pos = np.arange(e.shape[1], dtype=np.int64)[None]
                mask = np.ones(pos.shape, np.int64)
            r = self.lm.run(None, dict(inputs_embeds=e, attention_mask=mask, position_ids=pos, **past))
            out.append(pick(r[0][0, -1], out, rng))
            if out[-1] == STOP:
                break
            ids, pos = np.array([[out[-1]]], np.int64), pos[:, -1:] + 1
            mask = np.ones((1, mask.shape[1] + 1), np.int64)
            past = dict(zip(past, r[1:]))
        toks = np.array([[x for x in out if x < START] + [SILENCE] * 3], np.int64)
        return self.dec.run(None, dict(speech_tokens=np.concatenate([prompt, toks], 1), speaker_embeddings=spk, speaker_features=feat))[0].squeeze()
