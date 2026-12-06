package com.abgl.dms.reports;

import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.base.JRBasePrintPage;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportExporterCompatibilityTest {

    @Test
    void exportsPdfAndXlsxWithTheConfiguredJasperRuntime() throws Exception {
        JasperPrint print = new JasperPrint();
        print.setPageWidth(612);
        print.setPageHeight(792);
        print.addPage(new JRBasePrintPage());

        byte[] pdf = JasperExportManager.exportReportToPdf(print);
        assertTrue(new String(pdf, 0, 4).equals("%PDF"));

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        JRXlsxExporter exporter = new JRXlsxExporter();
        exporter.setExporterInput(new SimpleExporterInput(print));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(output));
        exporter.exportReport();

        byte[] xlsx = output.toByteArray();
        assertTrue(xlsx.length > 4);
        assertTrue(xlsx[0] == 'P' && xlsx[1] == 'K');
    }
}
