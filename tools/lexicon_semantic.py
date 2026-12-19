"""Optional local E5 ranking experiment. A score never decides whether to skip a row."""
from hashlib import sha256
import re
from lexicon_followup import definition, summarize

# Xenova/multilingual-e5-small, revision 761b726dd34fb83930e26aab4e9ac3899aa1fa78
FILES = {
    'tokenizer.json':'0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39',
    'model_quantized.onnx':'f80102d3f2a1229f387d3c81909990d8945513e347b0eab049f7de3c6f98c193',
}


def embed(texts, folder):
    import numpy as np
    import onnxruntime as ort
    from tokenizers import Tokenizer
    for name, checksum in FILES.items():
        if sha256((folder/name).read_bytes()).hexdigest() != checksum:
            raise ValueError('Model checksum mismatch for '+name)
    ort.disable_telemetry_events()
    options = ort.SessionOptions()
    options.intra_op_num_threads = 3
    model = ort.InferenceSession(str(folder/'model_quantized.onnx'), options, providers=['CPUExecutionProvider'])
    tok = Tokenizer.from_file(str(folder/'tokenizer.json'))
    if hasattr(tok, 'compile'):
        tok = tok.compile()
    pad = tok.token_to_id('<pad>')
    ordered = sorted(texts,key=lambda s:(len(s),s))
    result = {}
    for start in range(0,len(ordered),32):
        batch = ordered[start:start+32]
        encoded = tok.encode_batch(['query: '+s for s in batch])
        width = min(128, max(len(x.ids) for x in encoded))
        ids = np.full((len(batch),width),pad,dtype=np.int64)
        mask = np.zeros_like(ids)
        for i, x in enumerate(encoded):
            tokens = x.ids[:width-1] + [x.ids[-1]] if len(x.ids)>width else x.ids
            ids[i,:len(tokens)] = tokens
            mask[i,:len(tokens)] = 1
        hidden = model.run(None,dict(input_ids=ids,attention_mask=mask,token_type_ids=np.zeros_like(ids)))[0]
        pooled = (hidden*mask[...,None]).sum(axis=1)/mask.sum(axis=1,keepdims=True)
        pooled /= np.maximum(np.linalg.norm(pooled,axis=1,keepdims=True),1e-12)
        if not np.isfinite(pooled).all():
            raise ValueError('Invalid embedding')
        result.update(zip(batch,pooled))
    return result


def rank(data, folder):
    items, rows, gloss = data
    pairs = {}
    for eid, item in items.items():
        n = item['lead']['current_sense_ids']
        if item['state']!='next' or not n.isdigit() or 'sense_gap' not in item['lead']['flags']:
            continue
        zh = re.sub(r'〔[^〕]+〕|〈[^〉]+〉|（同 [^）]+）|[᠀-᡿]+','',definition(rows[eid]))
        _, heads, _ = summarize(gloss[int(n)][1])
        senses = [s for s in heads if re.search('[а-яёөүА-ЯЁӨҮ]', s)]
        if len(senses)>1 and re.search('[一-鿿]',zh):
            pairs[eid] = zh, senses
    vectors = embed({s for zh, senses in pairs.values() for s in [zh,*senses]},folder)
    # Prioritize a potential missing sense, never use a score as a translation.
    return {eid:1-min(float(vectors[zh] @ vectors[s]) for s in senses)
            for eid,(zh,senses) in pairs.items()}
