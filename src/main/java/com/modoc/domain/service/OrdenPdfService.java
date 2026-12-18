package com.modoc.domain.service;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.PartidaHoras;
import com.modoc.domain.entity.PartidaMaterial;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * S25: genera el PDF de una orden de compra con OpenPDF.
 * Usa Helvetica con codificación Cp1252 (WinAnsi), que incluye á é í ó ú ñ y la raya "—".
 * Los importes, subtotal, IVA y total son los guardados en la orden (no se recalculan aquí).
 * Moneda estilo es-MX: "$1,234.56". Fechas dd/MM/yyyy; la aprobación se muestra en hora del
 * centro de México (America/Mexico_City) como dd/MM/yyyy HH:mm.
 * El encabezado lleva el logo de MODOC a la izquierda del título; si el recurso del logo no
 * existe o no se puede leer, el PDF se genera sin logo y se registra una advertencia.
 */
@Service
public class OrdenPdfService {

    private static final Logger log = LoggerFactory.getLogger(OrdenPdfService.class);

    public static final String TITULO = "MODOC — Orden de Compra";
    public static final String SIN_DATO = "—";
    public static final String SIN_PARTIDAS = "Sin partidas";
    public static final ZoneId ZONA_APROBACION = ZoneId.of("America/Mexico_City");

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FORMATO_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DecimalFormatSymbols SIMBOLOS_MX = DecimalFormatSymbols.getInstance(Locale.of("es", "MX"));
    private static final Color GRIS_ENCABEZADO = new Color(230, 230, 230);

    static {
        // es-MX usa coma para miles y punto decimal; se fijan para no depender de la versión de CLDR
        SIMBOLOS_MX.setGroupingSeparator(',');
        SIMBOLOS_MX.setDecimalSeparator('.');
    }

    /** Logo del encabezado, en el classpath (src/main/resources). */
    public static final String RECURSO_LOGO = "pdf/logo-modoc.jpg";

    /** Tamaño máximo del logo en el encabezado (puntos); se conserva la proporción. */
    private static final float LOGO_ANCHO_MAX = 75f;
    private static final float LOGO_ALTO_MAX = 50f;

    private final String recursoLogo;

    public OrdenPdfService() {
        this(RECURSO_LOGO);
    }

    /** Permite indicar otro recurso para el logo (pruebas). */
    OrdenPdfService(String recursoLogo) {
        this.recursoLogo = recursoLogo;
    }

    private final Font fuenteTitulo = fuente(18, Font.BOLD);
    private final Font fuenteSeccion = fuente(13, Font.BOLD);
    private final Font fuenteNormal = fuente(10, Font.NORMAL);
    private final Font fuenteNegrita = fuente(10, Font.BOLD);

    private static Font fuente(float tamano, int estilo) {
        return FontFactory.getFont(FontFactory.HELVETICA, BaseFont.CP1252, tamano, estilo);
    }

    /** Moneda estilo es-MX: $1,234.56 (null = $0.00). */
    public static String moneda(BigDecimal valor) {
        DecimalFormat formato = new DecimalFormat("$#,##0.00", SIMBOLOS_MX);
        return formato.format(valor == null ? BigDecimal.ZERO : valor);
    }

    private static String numero(BigDecimal valor) {
        if (valor == null) {
            return SIN_DATO;
        }
        return new DecimalFormat("#,##0.###", SIMBOLOS_MX).format(valor);
    }

    private static String fecha(LocalDate fecha) {
        return fecha == null ? SIN_DATO : FORMATO_FECHA.format(fecha);
    }

    /** "Aprobada por: usuario el dd/MM/yyyy HH:mm" o "Aprobación: sin registro" si falta algún dato. */
    public static String textoAprobacion(Orden orden) {
        String usuario = orden.getUsuarioAprobacion();
        Instant instante = orden.getFechaAprobacion();
        if (usuario == null || usuario.isBlank() || instante == null) {
            return "Aprobación: sin registro";
        }
        return "Aprobada por: " + usuario + " el " + FORMATO_FECHA_HORA.format(instante.atZone(ZONA_APROBACION));
    }

    public byte[] generar(Orden orden) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.LETTER, 40, 40, 40, 40);
        try {
            PdfWriter.getInstance(documento, salida);
            documento.addTitle(TITULO + " " + orden.getFolio());
            documento.open();

            documento.add(encabezado());

            dato(documento, "Folio", orden.getFolio());
            dato(documento, "Estatus", orden.getEstatus() == null ? SIN_DATO : orden.getEstatus().name());
            dato(documento, "Proveedor", orden.getProveedor());
            dato(documento, "Tipo", orden.getTipo() == null ? SIN_DATO : orden.getTipo().name());
            dato(documento, "Fecha de solicitud", fecha(orden.getFechaSolicitud()));
            dato(documento, "Fecha requerida", fecha(orden.getFechaRequerida()));
            String observaciones = orden.getObservaciones();
            dato(documento, "Observaciones", observaciones == null || observaciones.isBlank() ? SIN_DATO : observaciones);

            Paragraph aprobacion = new Paragraph(textoAprobacion(orden), fuenteNegrita);
            aprobacion.setSpacingBefore(6);
            documento.add(aprobacion);

            seccion(documento, "Partidas de material");
            List<PartidaMaterial> materiales = orden.getPartidasMaterial() == null ? List.of() : orden.getPartidasMaterial();
            if (materiales.isEmpty()) {
                documento.add(new Paragraph(SIN_PARTIDAS, fuenteNormal));
            } else {
                PdfPTable tabla = tabla(new float[]{4.5f, 1.5f, 1.2f, 2f, 2f},
                        "Descripción", "Cantidad", "Unidad", "Precio unitario", "Importe");
                for (PartidaMaterial p : materiales) {
                    celda(tabla, p.getDescripcion(), Element.ALIGN_LEFT);
                    celda(tabla, numero(p.getCantidad()), Element.ALIGN_RIGHT);
                    celda(tabla, p.getUnidad() == null ? SIN_DATO : p.getUnidad().name(), Element.ALIGN_CENTER);
                    celda(tabla, moneda(p.getPrecioUnitario()), Element.ALIGN_RIGHT);
                    celda(tabla, moneda(p.getImporte()), Element.ALIGN_RIGHT);
                }
                documento.add(tabla);
            }

            seccion(documento, "Partidas de horas");
            List<PartidaHoras> horas = orden.getPartidasHoras() == null ? List.of() : orden.getPartidasHoras();
            if (horas.isEmpty()) {
                documento.add(new Paragraph(SIN_PARTIDAS, fuenteNormal));
            } else {
                PdfPTable tabla = tabla(new float[]{3.5f, 2.5f, 1.2f, 2f, 2f},
                        "Actividad", "Persona", "Horas", "Tarifa por hora", "Importe");
                for (PartidaHoras p : horas) {
                    celda(tabla, p.getActividad(), Element.ALIGN_LEFT);
                    celda(tabla, p.getPersona(), Element.ALIGN_LEFT);
                    celda(tabla, numero(p.getHoras()), Element.ALIGN_RIGHT);
                    celda(tabla, moneda(p.getTarifaHora()), Element.ALIGN_RIGHT);
                    celda(tabla, moneda(p.getImporte()), Element.ALIGN_RIGHT);
                }
                documento.add(tabla);
            }

            PdfPTable totales = new PdfPTable(new float[]{3f, 2f});
            totales.setWidthPercentage(40);
            totales.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totales.setSpacingBefore(14);
            total(totales, "Subtotal", orden.getSubtotal(), fuenteNormal);
            total(totales, "IVA (16%)", orden.getIva(), fuenteNormal);
            total(totales, "Total", orden.getTotal(), fuenteNegrita);
            documento.add(totales);
        } catch (DocumentException e) {
            throw new IllegalStateException("No se pudo generar el PDF de la orden", e);
        } finally {
            if (documento.isOpen()) {
                documento.close();
            }
        }
        return salida.toByteArray();
    }

    /** Encabezado sin bordes: logo a la izquierda y título centrado; sin logo, solo el título. */
    private PdfPTable encabezado() {
        Image logo = cargarLogo();
        PdfPTable tabla = logo == null ? new PdfPTable(1) : new PdfPTable(new float[]{1.2f, 6f});
        tabla.setWidthPercentage(100);
        tabla.setSpacingAfter(12);
        if (logo != null) {
            logo.scaleToFit(LOGO_ANCHO_MAX, LOGO_ALTO_MAX);
            PdfPCell celdaLogo = new PdfPCell(logo, false);
            celdaLogo.setBorder(Rectangle.NO_BORDER);
            celdaLogo.setHorizontalAlignment(Element.ALIGN_LEFT);
            celdaLogo.setVerticalAlignment(Element.ALIGN_MIDDLE);
            tabla.addCell(celdaLogo);
        }
        PdfPCell celdaTitulo = new PdfPCell(new Phrase(TITULO, fuenteTitulo));
        celdaTitulo.setBorder(Rectangle.NO_BORDER);
        celdaTitulo.setHorizontalAlignment(Element.ALIGN_CENTER);
        celdaTitulo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        tabla.addCell(celdaTitulo);
        return tabla;
    }

    /** Lee el logo del classpath; null si no existe o no es una imagen válida. */
    private Image cargarLogo() {
        try (InputStream entrada = OrdenPdfService.class.getClassLoader().getResourceAsStream(recursoLogo)) {
            if (entrada == null) {
                log.warn("No se encontró el logo del PDF en el classpath: {}", recursoLogo);
                return null;
            }
            return Image.getInstance(entrada.readAllBytes());
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo leer el logo del PDF ({}): {}", recursoLogo, e.getMessage());
            return null;
        }
    }

    private void dato(Document documento, String etiqueta, String valor) {
        Phrase frase = new Phrase();
        frase.add(new Phrase(etiqueta + ": ", fuenteNegrita));
        frase.add(new Phrase(valor == null ? SIN_DATO : valor, fuenteNormal));
        documento.add(new Paragraph(frase));
    }

    private void seccion(Document documento, String texto) {
        Paragraph p = new Paragraph(texto, fuenteSeccion);
        p.setSpacingBefore(14);
        p.setSpacingAfter(6);
        documento.add(p);
    }

    private PdfPTable tabla(float[] anchos, String... encabezados) {
        PdfPTable tabla = new PdfPTable(anchos);
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        for (String encabezado : encabezados) {
            PdfPCell celda = new PdfPCell(new Phrase(encabezado, fuenteNegrita));
            celda.setBackgroundColor(GRIS_ENCABEZADO);
            celda.setPadding(4);
            tabla.addCell(celda);
        }
        return tabla;
    }

    private void celda(PdfPTable tabla, String texto, int alineacion) {
        PdfPCell celda = new PdfPCell(new Phrase(texto == null ? SIN_DATO : texto, fuenteNormal));
        celda.setHorizontalAlignment(alineacion);
        celda.setPadding(4);
        tabla.addCell(celda);
    }

    private void total(PdfPTable tabla, String etiqueta, BigDecimal valor, Font fuente) {
        PdfPCell nombre = new PdfPCell(new Phrase(etiqueta, fuente));
        nombre.setBorder(Rectangle.NO_BORDER);
        nombre.setPadding(3);
        tabla.addCell(nombre);
        PdfPCell importe = new PdfPCell(new Phrase(moneda(valor), fuente));
        importe.setBorder(Rectangle.NO_BORDER);
        importe.setHorizontalAlignment(Element.ALIGN_RIGHT);
        importe.setPadding(3);
        tabla.addCell(importe);
    }
}
