package ec.com.antenasur.itext;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfShading;
import com.itextpdf.text.pdf.PdfWriter;

/**
 * Fondo vectorial de la credencial de la JRV, redibujado a partir del diseño oficial (591 × 1004 px)
 * con los colores de los logos del Tribunal Electoral y de CONPOCIIECH.
 *
 * <p>Las coordenadas se expresan en píxeles del diseño (origen arriba a la izquierda) y se escalan a la
 * tarjeta. El diseño tiene simetría de 180°: las formas superiores se dibujan una vez y rotadas para la
 * parte inferior. Las formas que tocan el borde se prolongan 30 px hacia afuera para cubrir el sangrado.
 */
final class FondoCredencialJrv {

    /** Azul CONPOCIIECH (palabra y anillo del emblema): bandas, cuñas y hexágonos sólidos. */
    static final BaseColor AZUL_CONPOCIIECH = new BaseColor(0x29, 0x31, 0x80);
    /** Azul TEC oscuro (extremo del degradado del logo TEC): formas intermedias. */
    static final BaseColor AZUL_TEC_OSCURO = new BaseColor(0x00, 0x3A, 0x75);
    /** Celeste del cielo del emblema de CONPOCIIECH: acentos (contornos, barras y triángulos). */
    static final BaseColor CELESTE = new BaseColor(0x22, 0xB0, 0xE2);
    /** Hexágonos de textura, casi imperceptibles. */
    private static final BaseColor TEXTURA = new BaseColor(0xF7, 0xF8, 0xFA);
    private static final BaseColor TEXTURA_CONTORNO = new BaseColor(0xF1, 0xF5, 0xFB);

    private static final float ANCHO_DISENO = 591f;
    private static final float ALTO_DISENO = 1004f;

    private final PdfContentByte cb;
    private final PdfWriter escritor;
    private final float sx;
    private final float sy;
    private final float alto;

    private FondoCredencialJrv(PdfContentByte cb, PdfWriter escritor, float ancho, float alto) {
        this.cb = cb;
        this.escritor = escritor;
        this.sx = ancho / ANCHO_DISENO;
        this.sy = alto / ALTO_DISENO;
        this.alto = alto;
    }

    /** Dibuja el fondo en el rectángulo (0, 0, ancho, alto) de {@code cb}, más lo que cubra el sangrado. */
    static void dibujar(PdfContentByte cb, PdfWriter escritor, float ancho, float alto) {
        new FondoCredencialJrv(cb, escritor, ancho, alto).componer();
    }

    private void componer() {
        textura();
        for (boolean rotado : new boolean[] { false, true }) {
            // Banda superior (e inferior al rotar).
            poligono(rotado, AZUL_CONPOCIIECH, -30, -30, 621, -30, 621, 48, -30, 48);
            // Centro de la banda: triángulo de acento y cuña oscura.
            poligono(rotado, CELESTE, 133, -30, 318, -30, 230, 17);
            poligono(rotado, AZUL_TEC_OSCURO, 230, 17, 318, -30, 359.7f, -30, 280, 41);
            // Esquina derecha: triángulo con degradado (celeste a azul TEC oscuro) y cuña azul.
            degradado(rotado, 337, -30, 621, -30, 621, 254);
            poligono(rotado, AZUL_CONPOCIIECH, 340.6f, -30, 430, -30, 621, 150.4f, 621, 163.7f);
            // Esquina izquierda: hexágonos sólidos, contornos de acento y barras redondeadas.
            hexagono(rotado, AZUL_CONPOCIIECH, null, 0, 3, 10, 55, 83);
            hexagono(rotado, AZUL_CONPOCIIECH, null, 0, 62, 48, 114, 108);
            hexagono(rotado, AZUL_CONPOCIIECH, null, 0, 28, 79, 59, 114);
            hexagono(rotado, null, CELESTE, 3, 20, -18, 75, 46);
            hexagono(rotado, null, CELESTE, 3, 35, 47, 89, 109);
            barra(rotado, CELESTE, 83, 27, 126, 33);
            barra(rotado, CELESTE, -30, 94, 26, 100);
        }
    }

    /** Hexágonos y barras de textura del área blanca (no se rotan: son distintos arriba y abajo). */
    private void textura() {
        float[][] rellenos = { { -60, 45, 190, 300 }, { 200, 20, 350, 150 }, { 218, 125, 473, 400 },
                { 44, 298, 193, 470 }, { 398, 535, 547, 705 }, { 118, 585, 373, 880 }, { 402, 705, 660, 985 },
                { 240, 855, 390, 1030 } };
        for (float[] h : rellenos) {
            hexagono(false, TEXTURA, null, 0, h[0], h[1], h[2], h[3]);
        }
        float[][] contornos = { { 123, 305, 390, 560 }, { 200, 395, 468, 700 }, { 55, 60, 330, 300 } };
        for (float[] h : contornos) {
            hexagono(false, null, TEXTURA_CONTORNO, 8, h[0], h[1], h[2], h[3]);
        }
        barra(false, TEXTURA_CONTORNO, -30, 372, 85, 402);
        barra(false, TEXTURA_CONTORNO, 505, 600, 640, 630);
    }

    // ------------------------------------------------------------------------------------------

    private float x(boolean rotado, float px) {
        return (rotado ? ANCHO_DISENO - px : px) * sx;
    }

    private float y(boolean rotado, float py) {
        return alto - (rotado ? ALTO_DISENO - py : py) * sy;
    }

    private void trazar(boolean rotado, float... p) {
        cb.moveTo(x(rotado, p[0]), y(rotado, p[1]));
        for (int i = 2; i < p.length; i += 2) {
            cb.lineTo(x(rotado, p[i]), y(rotado, p[i + 1]));
        }
        cb.closePath();
    }

    private void poligono(boolean rotado, BaseColor color, float... p) {
        cb.saveState();
        cb.setColorFill(color);
        trazar(rotado, p);
        cb.fill();
        cb.restoreState();
    }

    /** Triángulo con degradado horizontal del diseño: celeste en el filo interior, azul oscuro al borde. */
    private void degradado(boolean rotado, float... p) {
        PdfShading sombra = PdfShading.simpleAxial(escritor, x(rotado, 430), 0, x(rotado, 591), 0, CELESTE,
                AZUL_TEC_OSCURO, true, true);
        cb.saveState();
        trazar(rotado, p);
        cb.clip();
        cb.newPath();
        cb.paintShading(sombra);
        cb.restoreState();
    }

    /** Hexágono con vértice arriba, inscrito en el rectángulo (x0, y0)–(x1, y1) del diseño. */
    private void hexagono(boolean rotado, BaseColor relleno, BaseColor contorno, float grosor, float x0, float y0,
            float x1, float y1) {
        float cx = (x0 + x1) / 2, cuarto = (y1 - y0) / 4;
        cb.saveState();
        trazar(rotado, cx, y0, x1, y0 + cuarto, x1, y1 - cuarto, cx, y1, x0, y1 - cuarto, x0, y0 + cuarto);
        if (relleno != null) {
            cb.setColorFill(relleno);
            cb.fill();
        } else {
            cb.setColorStroke(contorno);
            cb.setLineWidth(grosor * sx);
            cb.stroke();
        }
        cb.restoreState();
    }

    /** Barra de extremos redondeados (píldora) en el rectángulo (x0, y0)–(x1, y1) del diseño. */
    private void barra(boolean rotado, BaseColor color, float x0, float y0, float x1, float y1) {
        float izquierda = Math.min(x(rotado, x0), x(rotado, x1));
        float derecha = Math.max(x(rotado, x0), x(rotado, x1));
        float abajo = Math.min(y(rotado, y0), y(rotado, y1));
        float arriba = Math.max(y(rotado, y0), y(rotado, y1));
        cb.saveState();
        cb.setColorFill(color);
        cb.roundRectangle(izquierda, abajo, derecha - izquierda, arriba - abajo, (arriba - abajo) / 2);
        cb.fill();
        cb.restoreState();
    }
}
