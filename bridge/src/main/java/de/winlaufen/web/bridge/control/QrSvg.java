package de.winlaufen.web.bridge.control;

import io.nayuki.qrcodegen.QrCode;

/**
 * A result address as QR code (#126), generated on this computer, without an online service.
 *
 * <p>The one implementation for display, saving and printing: Bridge Control shows this image,
 * converts it to a picture file and prints it. Black on white with the quiet zone of four modules
 * that the standard requires, because a coloured or cropped code fails on many phone cameras.
 * The encoder is the embedded QR Code generator library of Project Nayuki (MIT, see
 * {@code META-INF/LICENSE-qrcodegen.txt}).
 */
final class QrSvg {

    private static final int QUIET_ZONE = 4;
    /** Pixels per module for the intrinsic size, which a picture file inherits. */
    private static final int PIXELS_PER_MODULE = 10;

    private QrSvg() { }

    static String of(String text) {
        QrCode qr = QrCode.encodeText(text, QrCode.Ecc.MEDIUM);
        int size = qr.size + 2 * QUIET_ZONE;
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < qr.size; y++) {
            for (int x = 0; x < qr.size; x++) {
                if (qr.getModule(x, y)) {
                    path.append('M').append(x + QUIET_ZONE).append(',').append(y + QUIET_ZONE).append("h1v1h-1z");
                }
            }
        }
        int pixels = size * PIXELS_PER_MODULE;
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" version=\"1.1\" width=\"" + pixels
                + "\" height=\"" + pixels + "\" viewBox=\"0 0 " + size + " " + size
                + "\" shape-rendering=\"crispEdges\">\n"
                + "<rect width=\"" + size + "\" height=\"" + size + "\" fill=\"#ffffff\"/>\n"
                + "<path d=\"" + path + "\" fill=\"#000000\"/>\n"
                + "</svg>\n";
    }
}
