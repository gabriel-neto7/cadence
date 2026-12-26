"""Portão de CVEs: falha se alguma biblioteca que vai dentro do app tiver vulnerabilidade conhecida.

Antes, gere a lista:  gradle -q :app:dependencies --configuration releaseRuntimeClasspath > build/dependencias.txt
Depois:               python tools/checar_cves.py build/dependencias.txt
As ferramentas de compilar (Android, Kotlin) não vão no app e não entram aqui: o risco delas está no SEGURANCA.md.
Só fala com dois endereços oficiais: OSV.dev (Google) e o catálogo KEV da CISA.
"""
import json
import re
import sys
import urllib.request

KEV = "https://raw.githubusercontent.com/cisagov/kev-data/main/known_exploited_vulnerabilities.json"
OSV = "https://api.osv.dev/v1/"
LINHA = re.compile(r"[+\\]--- ([\w.\-]+:[\w.\-]+)(?::([\w.\-]+))?(?: -> ([\w.\-]+))?")


def baixar(url, dados=None):
    pedido = urllib.request.Request(url, json.dumps(dados).encode() if dados else None, {"Content-Type": "application/json"})
    with urllib.request.urlopen(pedido, timeout=30) as r:
        return json.load(r)


def bibliotecas(dependencias):
    return sorted({(m[1], m[3] or m[2]) for m in LINHA.finditer(dependencias) if m[3] or m[2]})


def main():
    lista = bibliotecas(open(sys.argv[1], encoding="utf-8", errors="replace").read())
    if len(lista) < 50:
        sys.exit(f"Só {len(lista)} bibliotecas na lista: o arquivo de dependências está incompleto.")
    kev = baixar(KEV)
    exploradas = {v["cveID"] for v in kev["vulnerabilities"]}
    consulta = [{"package": {"name": n, "ecosystem": "Maven"}, "version": v} for n, v in lista]
    respostas = baixar(OSV + "querybatch", {"queries": consulta})["results"]
    abertas = 0
    for (nome, versao), r in zip(lista, respostas, strict=True):
        for v in r.get("vulns", []):
            detalhe = baixar(OSV + "vulns/" + v["id"])
            nomes = {v["id"], *detalhe.get("aliases", [])}
            abertas += 1
            print(f"{'EXPLORADA ' if nomes & exploradas else ''}{nome} {versao}: {', '.join(sorted(nomes))} {detalhe.get('summary', '')}")
    print(f"{len(lista)} bibliotecas, KEV {kev['catalogVersion']}, {abertas} vulnerabilidades abertas")
    sys.exit(1 if abertas else 0)


if __name__ == "__main__":
    main()
