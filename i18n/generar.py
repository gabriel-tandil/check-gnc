import sys, os, re
sys.path.insert(0, os.path.dirname(__file__))
from textos import T, DTC
res = sys.argv[1]
def esc(s):
    s = s.replace('&','&amp;').replace('<','&lt;').replace('>','&gt;')
    s = s.replace('\\','\\\\').replace("'", "\\'").replace('"','\\"')
    if s[:1] in '@?': s = '\\'+s
    return s
def escribir(carpeta, col, nota):
    os.makedirs(os.path.join(res, carpeta), exist_ok=True)
    with open(os.path.join(res, carpeta, 'strings.xml'), 'w') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n')
        f.write(f'<!-- {nota} Generado desde i18n/textos.py: editá ese archivo. -->\n<resources>\n')
        for k, *v in T:
            f.write(f'    <string name="{k}">{esc(v[col])}</string>\n')
        for c, *v in DTC:
            f.write(f'    <string name="dtc_{c.lower()}">{esc(v[col])}</string>\n')
        f.write('</resources>\n')
escribir('values', 1, 'Inglés: el idioma por defecto.')
escribir('values-es', 0, 'Español.')
keys=[k for k,*_ in T]; assert len(keys)==len(set(keys))
for k,es,en in T:
    a=re.findall(r'%\d\$[sd]',es); b=re.findall(r'%\d\$[sd]',en)
    assert sorted(a)==sorted(b),(k,a,b)
print(len(T), len(DTC))

# Descripciones de códigos: tabla código → recurso, para la app.
kt = os.path.join(res, '..', 'kotlin', 'ar', 'gncobd', 'Descripciones.kt')
with open(kt, 'w') as f:
    f.write('package ar.gncobd\n\n// Generado desde i18n/textos.py: editá ese archivo y corré i18n/generar.py.\n\n')
    f.write('import android.content.Context\n\n')
    f.write('/** Descripción de los códigos más comunes, en el idioma de la app. */\nobject Descripciones {\n')
    f.write('    private val RECURSOS = mapOf(\n')
    for c, *_ in DTC:
        f.write(f'        "{c}" to R.string.dtc_{c.lower()},\n')
    f.write('    )\n\n')
    f.write('    /** null si el código no está en la lista. */\n')
    f.write('    fun de(context: Context, codigo: String): String? = RECURSOS[codigo]?.let { Idioma.texto(context, it) }\n}\n')
