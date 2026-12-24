"""Arma la ayuda desde las plantillas de i18n/ayuda/: las páginas de GitHub (docs/ayuda/<idioma>.md)
y la copia que muestra la app sin internet (app/src/main/assets/ayuda/<idioma>.md).

Uso: python3 i18n/generar_ayuda.py

En las plantillas, {{clave}} se reemplaza por el texto de la app en ese idioma (los de
textos.py o idiomas/<etiqueta>.py), para que la ayuda nombre los botones y tarjetas igual que
la pantalla. La app la abre con el botón de la barra de arriba.
"""
import importlib.util
import os
import re

AQUI = os.path.dirname(os.path.abspath(__file__))
SALIDA = os.path.join(AQUI, '..', 'docs', 'ayuda')
ASSETS = os.path.join(AQUI, '..', 'app', 'src', 'main', 'assets', 'ayuda')
MARCA = re.compile(r'\{\{([a-z_0-9]+)\}\}')


def cargar(ruta):
    spec = importlib.util.spec_from_file_location(os.path.basename(ruta)[:-3], ruta)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


base = cargar(os.path.join(AQUI, 'textos.py'))
textos = {'es': {k: es for k, es, _ in base.T}, 'en': {k: en for k, _, en in base.T}}
nombres = {'es': 'Español', 'en': 'English'}
for f in sorted(os.listdir(os.path.join(AQUI, 'idiomas'))):
    if f.endswith('.py'):
        m = cargar(os.path.join(AQUI, 'idiomas', f))
        textos[f[:-3]] = m.TEXTOS
        nombres[f[:-3]] = m.NOMBRE

os.makedirs(SALIDA, exist_ok=True)
os.makedirs(ASSETS, exist_ok=True)
hechos = []
for f in sorted(os.listdir(os.path.join(AQUI, 'ayuda'))):
    etiqueta = f[:-3]
    with open(os.path.join(AQUI, 'ayuda', f), encoding='utf-8') as e:
        plantilla = e.read()
    t = textos[etiqueta]
    def poner(m):
        return t[m.group(1)].replace('\\"', '"').replace('…', '…')
    texto = MARCA.sub(poner, plantilla)
    otros = ' · '.join(f'[{nombres[o]}]({o}.md)' for o in sorted(textos) if o != etiqueta and os.path.exists(os.path.join(AQUI, 'ayuda', o + '.md')))
    with open(os.path.join(SALIDA, f), 'w', encoding='utf-8') as s:
        s.write(f'<!-- Generado desde i18n/ayuda/{f}: editá la plantilla y corré i18n/generar_ayuda.py. -->\n')
        s.write(texto.rstrip() + '\n\n---\n\n' + otros + '\n')
    # La misma ayuda dentro de la app (sin la lista de idiomas), para leerla sin internet.
    with open(os.path.join(ASSETS, f), 'w', encoding='utf-8') as s:
        s.write(texto.rstrip() + '\n')
    hechos.append(etiqueta)
assert set(hechos) == set(textos), set(textos) ^ set(hechos)
print(', '.join(hechos))
