package com.modoc.domain.service;

import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.TipoOrden;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PRStream;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfNumber;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** El encabezado del PDF lleva el logo de MODOC a la izquierda del título. */
class OrdenPdfServiceTest {

    private static Orden orden() {
        return Orden.builder()
                .folio("OC-2025-0001")
                .tipo(TipoOrden.COMPRA)
                .proveedor("ACME")
                .estatus(EstatusOrden.APROBADA)
                .fechaSolicitud(LocalDate.of(2025, 1, 15))
                .fechaRequerida(LocalDate.of(2025, 1, 20))
                .subtotal(new BigDecimal("100.00"))
                .iva(new BigDecimal("16.00"))
                .total(new BigDecimal("116.00"))
                .build();
    }

    /** Imágenes de la primera página como [ancho, alto] en píxeles. */
    private static List<int[]> imagenesPrimeraPagina(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            List<int[]> imagenes = new ArrayList<>();
            PdfDictionary recursos = reader.getPageN(1).getAsDict(PdfName.RESOURCES);
            PdfDictionary xobjects = recursos == null ? null : recursos.getAsDict(PdfName.XOBJECT);
            if (xobjects != null) {
                for (PdfName nombre : xobjects.getKeys()) {
                    PRStream stream = (PRStream) PdfReader.getPdfObject(xobjects.get(nombre));
                    if (PdfName.IMAGE.equals(stream.get(PdfName.SUBTYPE))) {
                        imagenes.add(new int[]{
                                ((PdfNumber) stream.get(PdfName.WIDTH)).intValue(),
                                ((PdfNumber) stream.get(PdfName.HEIGHT)).intValue()});
                    }
                }
            }
            return imagenes;
        } finally {
            reader.close();
        }
    }

    private static String textoPrimeraPagina(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        } finally {
            reader.close();
        }
    }

    @Test
    void elEncabezadoIncluyeElLogoDeModocYConservaElTitulo() throws Exception {
        byte[] pdf = new OrdenPdfService().generar(orden());

        List<int[]> imagenes = imagenesPrimeraPagina(pdf);
        assertThat(imagenes).hasSize(1);
        assertThat(imagenes.get(0)).containsExactly(525, 350); // logo-modoc.jpg
        String texto = textoPrimeraPagina(pdf);
        assertThat(texto).contains(OrdenPdfService.TITULO);
        assertThat(texto).contains("OC-2025-0001");
    }

    @Test
    void sinElRecursoDelLogoElPdfSeGeneraSinImagenYConElTitulo() throws Exception {
        byte[] pdf = new OrdenPdfService("pdf/no-existe.jpg").generar(orden());

        assertThat(imagenesPrimeraPagina(pdf)).isEmpty();
        String texto = textoPrimeraPagina(pdf);
        assertThat(texto).contains(OrdenPdfService.TITULO);
        assertThat(texto).contains("OC-2025-0001");
    }
}
