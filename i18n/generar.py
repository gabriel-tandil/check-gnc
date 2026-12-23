"""Arma los strings.xml de cada idioma y la tabla de descripciones de códigos.

Uso: python3 i18n/generar.py app/src/main/res

- textos.py: cada texto en español y en inglés (inglés es el idioma por defecto).
- idiomas/<etiqueta>.py: los demás idiomas, con NOMBRE, TEXTOS (clave → texto) y DTC
  (código → descripción). Tienen que tener todas las claves y los mismos %1$s / %1$d.
"""
import importlib.util
import os
import re
import sys

AQUI = os.path.dirname(os.path.abspath(__file__))


def cargar(ruta):
    spec = importlib.util.spec_from_file_location(os.path.basename(ruta)[:-3], ruta)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


base = cargar(os.path.join(AQUI, 'textos.py'))
T, DTC = base.T, base.DTC
CLAVES = [k for k, *_ in T]
assert len(CLAVES) == len(set(CLAVES))
EN = {k: en for k, _, en in T}
ES = {k: es for k, es, _ in T}
DTC_EN = {c: en for c, _, en in DTC}
DTC_ES = {c: es for c, es, _ in DTC}
FORMATO = re.compile(r'%\d\$[sd]')


def esc(s):
    s = s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')
    s = s.replace('\\', '\\\\').replace("'", "\\'").replace('"', '\\"')
    if s[:1] in '@?':
        s = '\\' + s
    return s


def revisar(nombre, textos, dtc):
    faltan = [k for k in CLAVES if k not in textos]
    sobran = [k for k in textos if k not in EN]
    assert not faltan and not sobran, (nombre, faltan, sobran)
    for k in CLAVES:
        assert sorted(FORMATO.findall(textos[k])) == sorted(FORMATO.findall(EN[k])), (nombre, k, textos[k])
        assert textos[k].strip(), (nombre, k)
    assert set(dtc) == set(DTC_EN), (nombre, set(DTC_EN) ^ set(dtc))


def escribir(res, carpeta, nota, textos, dtc):
    os.makedirs(os.path.join(res, carpeta), exist_ok=True)
    with open(os.path.join(res, carpeta, 'strings.xml'), 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n')
        f.write(f'<!-- {nota} Generado desde i18n/: editá esos archivos y corré i18n/generar.py. -->\n<resources>\n')
        for k in CLAVES:
            f.write(f'    <string name="{k}">{esc(textos[k])}</string>\n')
        for c, *_ in DTC:
            f.write(f'    <string name="dtc_{c.lower()}">{esc(dtc[c])}</string>\n')
        f.write('</resources>\n')


def main(res):
    revisar('es', ES, DTC_ES)
    escribir(res, 'values', 'Inglés: el idioma por defecto.', EN, DTC_EN)
    escribir(res, 'values-es', 'Español.', ES, DTC_ES)
    nombres = {'es': 'Español', 'en': 'English'}
    for archivo in sorted(os.listdir(os.path.join(AQUI, 'idiomas'))):
        if not archivo.endswith('.py'):
            continue
        etiqueta = archivo[:-3]
        m = cargar(os.path.join(AQUI, 'idiomas', archivo))
        revisar(etiqueta, m.TEXTOS, m.DTC)
        escribir(res, 'values-' + etiqueta, m.NOMBRE + '.', m.TEXTOS, m.DTC)
        nombres[etiqueta] = m.NOMBRE

    # Descripciones de códigos: tabla código → recurso.
    kotlin = os.path.join(res, '..', 'kotlin', 'ar', 'gncobd')
    with open(os.path.join(kotlin, 'Descripciones.kt'), 'w', encoding='utf-8') as f:
        f.write('package ar.gncobd\n\n// Generado desde i18n/: editá esos archivos y corré i18n/generar.py.\n\n')
        f.write('import android.content.Context\n\n')
        f.write('/** Descripción de los códigos más comunes, en el idioma de la app. */\nobject Descripciones {\n')
        f.write('    private val RECURSOS = mapOf(\n')
        for c, *_ in DTC:
            f.write(f'        "{c}" to R.string.dtc_{c.lower()},\n')
        f.write('    )\n\n    /** null si el código no está en la lista. */\n')
        f.write('    fun de(context: Context, codigo: String): String? = RECURSOS[codigo]?.let { Idioma.texto(context, it) }\n}\n')

    # Idiomas disponibles, para la tarjeta Idioma.
    with open(os.path.join(kotlin, 'Idiomas.kt'), 'w', encoding='utf-8') as f:
        f.write('package ar.gncobd\n\n// Generado desde i18n/: editá esos archivos y corré i18n/generar.py.\n\n')
        f.write('/** Idiomas que tiene la app: etiqueta → nombre en ese idioma. */\n')
        f.write('val IDIOMAS: Map<String, String> = linkedMapOf(\n')
        for e, n in nombres.items():
            f.write(f'    "{e}" to "{n}",\n')
        f.write(')\n')
    print(', '.join(nombres))


main(sys.argv[1])
