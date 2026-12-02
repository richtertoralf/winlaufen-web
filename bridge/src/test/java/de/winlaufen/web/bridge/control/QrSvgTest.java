package de.winlaufen.web.bridge.control;

import io.nayuki.qrcodegen.QrCode;
import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #126: the QR code of a result address, as one image for display, saving and printing. */
class QrSvgTest {

    @Test
    void drawsEveryDarkModuleInsideTheQuietZone() {
        String url = "http://192.168.1.30:44440/";
        QrCode qr = QrCode.encodeText(url, QrCode.Ecc.MEDIUM);
        String svg = QrSvg.of(url);

        int size = qr.size + 8;
        assertTrue(svg.contains("viewBox=\"0 0 " + size + " " + size + "\""), svg);
        assertTrue(svg.contains("width=\"" + size * 10 + "\""), "an intrinsic size for the picture file");
        assertTrue(svg.contains("fill=\"#ffffff\"") && svg.contains("fill=\"#000000\""),
                "black on white, the contrast every phone camera reads");
        int dark = 0;
        for (int y = 0; y < qr.size; y++) {
            for (int x = 0; x < qr.size; x++) {
                if (qr.getModule(x, y)) {
                    dark++;
                    assertTrue(svg.contains("M" + (x + 4) + "," + (y + 4) + "h1v1h-1z"), "module " + x + "," + y);
                }
            }
        }
        Matcher modules = Pattern.compile("M\\d+,\\d+h1v1h-1z").matcher(svg);
        int drawn = 0;
        while (modules.find()) {
            drawn++;
        }
        assertEquals(dark, drawn, "exactly the dark modules, nothing else");
    }

    @Test
    void containsNoReferenceToAnythingOutsideTheImage() {
        String svg = QrSvg.of("https://lauf1.ergebnisse.example.org/");

        assertFalse(svg.contains("href"), "no linked resource");
        assertFalse(svg.contains("<script"), "no script");
        assertFalse(svg.contains("lauf1.ergebnisse"), "the address is only encoded, never inserted as text");
    }
}
