"""Explicit one-time public download. The serving process always runs offline."""
from hashlib import file_digest
from urllib.request import urlopen
from shutil import copyfileobj

from .embedding_service import MODEL, CACHE, REVISION

FILES = ("config.json", "config_sentence_transformers.json", "modules.json",
         "sentence_bert_config.json", "special_tokens_map.json", "tokenizer.json",
         "tokenizer_config.json", "vocab.txt", "1_Pooling/config.json", "model.safetensors")

if __name__ == "__main__":
    for name in FILES:
        target = CACHE / name
        target.parent.mkdir(exist_ok=True, parents=True)
        temporary = target.with_suffix(".tmp")
        with urlopen(f"https://huggingface.co/{MODEL}/resolve/{REVISION}/{name}", timeout=180) as src:
            with temporary.open("wb") as dest:
                copyfileobj(src, dest)
        if name == "model.safetensors":
            with temporary.open("rb") as f:
                if file_digest(f, "sha256").hexdigest() != (
                        "53aa51172d142c89d9012cce15ae4d6cc0ca6895895114379cacb4fab128d9db"):
                    raise ValueError("Unexpected MiniLM weights")
        temporary.replace(target)
