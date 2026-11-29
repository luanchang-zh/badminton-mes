package com.badminton.mes.common.office;

import java.awt.Color;
import java.awt.Rectangle;
import java.io.IOException;
import java.util.List;

import com.badminton.mes.common.core.GlobalErrorCodeConstants;
import com.badminton.mes.common.exception.ServiceException;
import com.badminton.mes.common.office.OfficeExportModels.ProcessSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.ProductionBriefData;
import com.badminton.mes.common.office.OfficeExportModels.QualityItemRow;
import com.badminton.mes.common.office.OfficeExportModels.QualityReportData;
import com.badminton.mes.common.office.OfficeExportModels.WageSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.WorkOrderProgressRow;
import org.apache.commons.io.output.ByteArrayOutputStream;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xslf.usermodel.SlideLayout;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTableRow;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Service;

/**
 * 基于 Apache POI 的多格式文档导出服务（Excel / Word / PPT）。
 *
 * <p>统一结合 {@code Apache Commons IO} 与 {@code Apache Commons Lang3} 处理流缓冲与空值安全，
 * 支持在 Ubuntu 无头环境生成并在 LibreOffice 下直接预览。
 */
@Service
public class OfficeExportService {

    /**
     * 导出「生产订单进度 + 计件工资汇总」双页签 Excel（.xlsx），包含合并表头、样式与 SUM 汇总公式。
     */
    public byte[] exportProductionAndWageExcel(List<WorkOrderProgressRow> orders, List<WageSummaryRow> wages) {
        List<WorkOrderProgressRow> safeOrders = orders == null ? List.of() : orders;
        List<WageSummaryRow> safeWages = wages == null ? List.of() : wages;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle titleStyle = createTitleStyle(workbook);
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle bodyStyle = createBodyStyle(workbook);
            CellStyle numberStyle = createNumberStyle(workbook, "#,##0");
            CellStyle currencyStyle = createNumberStyle(workbook, "#,##0.00");
            CellStyle totalStyle = createTotalStyle(workbook, "#,##0");
            CellStyle totalCurrencyStyle = createTotalStyle(workbook, "#,##0.00");

            buildOrderSheet(workbook, safeOrders, titleStyle, headerStyle, bodyStyle, numberStyle, totalStyle);
            buildWageSheet(workbook, safeWages, titleStyle, headerStyle, bodyStyle, numberStyle, currencyStyle, totalStyle, totalCurrencyStyle);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new ServiceException(GlobalErrorCodeConstants.SYSTEM_ERROR, "生成 Excel 报表失败: " + ex.getMessage());
        }
    }

    /**
     * 导出单批次质量检验报告 Word（.docx）。
     */
    public byte[] exportQualityInspectionWord(QualityReportData data) {
        QualityReportData safe = data == null
                ? new QualityReportData("-", "-", "-", 0, "暂无数据", "-", "-", List.of())
                : data;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph titlePara = document.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setBold(true);
            titleRun.setFontSize(18);
            titleRun.setText("羽毛球 MES 单批次质量检验报告");

            XWPFParagraph subPara = document.createParagraph();
            subPara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun subRun = subPara.createRun();
            subRun.setFontSize(10);
            subRun.setColor("595959");
            subRun.setText("检验单号：" + blankFallback(safe.inspectionNo())
                    + "    产品批次：" + blankFallback(safe.batchNo())
                    + "    检验时间：" + blankFallback(safe.inspectedAt()));

            // 基础信息表
            XWPFTable metaTable = document.createTable(3, 4);
            setCellText(metaTable.getRow(0), 0, "产品名称", true);
            setCellText(metaTable.getRow(0), 1, blankFallback(safe.productName()), false);
            setCellText(metaTable.getRow(0), 2, "产品批次", true);
            setCellText(metaTable.getRow(0), 3, blankFallback(safe.batchNo()), false);

            setCellText(metaTable.getRow(1), 0, "抽样数量", true);
            setCellText(metaTable.getRow(1), 1, String.valueOf(safe.sampleQuantity()), false);
            setCellText(metaTable.getRow(1), 2, "综合判定结论", true);
            setCellText(metaTable.getRow(1), 3, blankFallback(safe.conclusion()), false);

            setCellText(metaTable.getRow(2), 0, "检验单号", true);
            setCellText(metaTable.getRow(2), 1, blankFallback(safe.inspectionNo()), false);
            setCellText(metaTable.getRow(2), 2, "检验时间", true);
            setCellText(metaTable.getRow(2), 3, blankFallback(safe.inspectedAt()), false);

            XWPFParagraph sectionHeader = document.createParagraph();
            sectionHeader.setSpacingBefore(240);
            XWPFRun secRun = sectionHeader.createRun();
            secRun.setBold(true);
            secRun.setFontSize(13);
            secRun.setText("一、检验项目明细");

            List<QualityItemRow> items = safe.items() == null ? List.of() : safe.items();
            int rowCount = Math.max(1, items.size()) + 1;
            XWPFTable detailTable = document.createTable(rowCount, 6);
            String[] headers = {"项目编码", "项目名称", "标准值", "实测值", "单项判定", "不良说明"};
            for (int c = 0; c < headers.length; c++) {
                setCellText(detailTable.getRow(0), c, headers[c], true);
            }
            if (items.isEmpty()) {
                setCellText(detailTable.getRow(1), 0, "-", false);
                setCellText(detailTable.getRow(1), 1, "暂无检验项目记录", false);
                setCellText(detailTable.getRow(1), 2, "-", false);
                setCellText(detailTable.getRow(1), 3, "-", false);
                setCellText(detailTable.getRow(1), 4, "-", false);
                setCellText(detailTable.getRow(1), 5, "-", false);
            } else {
                for (int i = 0; i < items.size(); i++) {
                    QualityItemRow item = items.get(i);
                    XWPFTableRow row = detailTable.getRow(i + 1);
                    setCellText(row, 0, blankFallback(item.itemCode()), false);
                    setCellText(row, 1, blankFallback(item.itemName()), false);
                    setCellText(row, 2, blankFallback(item.standardValue()), false);
                    setCellText(row, 3, blankFallback(item.measuredValue()), false);
                    setCellText(row, 4, blankFallback(item.judgmentResult()), false);
                    setCellText(row, 5, blankFallback(item.defectDescription()), false);
                }
            }

            XWPFParagraph conclusionHeader = document.createParagraph();
            conclusionHeader.setSpacingBefore(240);
            XWPFRun conTitle = conclusionHeader.createRun();
            conTitle.setBold(true);
            conTitle.setFontSize(13);
            conTitle.setText("二、质量结论与处置建议");

            XWPFParagraph conclusionBody = document.createParagraph();
            XWPFRun conBody = conclusionBody.createRun();
            conBody.setFontSize(11);
            conBody.setText("综合判定结论：" + blankFallback(safe.conclusion())
                    + "。处置意见：" + blankFallback(safe.disposition()) + "。");

            document.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new ServiceException(GlobalErrorCodeConstants.SYSTEM_ERROR, "生成 Word 质检报告失败: " + ex.getMessage());
        }
    }

    /**
     * 导出生产日报/周报摘要幻灯片（.pptx），固定生成 4 页结构化演示文稿。
     */
    public byte[] exportProductionBriefPpt(ProductionBriefData data) {
        ProductionBriefData safe = data == null
                ? new ProductionBriefData("羽毛球 MES 生产运行简报", "实时汇总", "-", 0, 0, "0.0%", 0, 0, List.of(), List.of())
                : data;
        try (XMLSlideShow ppt = new XMLSlideShow();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ppt.setPageSize(new java.awt.Dimension(960, 540));

            // 第 1 页：封面
            XSLFSlide cover = ppt.createSlide(ppt.getSlideMasters().get(0).getLayout(SlideLayout.BLANK));
            addBox(cover, new Rectangle(80, 150, 800, 90), blankFallback(safe.title()), 32, true, new Color(15, 23, 42));
            addBox(cover, new Rectangle(80, 250, 800, 50),
                    "统计周期：" + blankFallback(safe.reportPeriod()) + "    生成时间：" + blankFallback(safe.generatedAt()),
                    16, false, new Color(71, 85, 105));

            // 第 2 页：核心 KPI 概览
            XSLFSlide kpiSlide = ppt.createSlide(ppt.getSlideMasters().get(0).getLayout(SlideLayout.BLANK));
            addBox(kpiSlide, new Rectangle(50, 32, 860, 44), "核心运行指标概览", 24, true, new Color(15, 23, 42));
            addKpiCard(kpiSlide, new Rectangle(50, 110, 200, 130), "计划总量", String.valueOf(safe.planQuantity()), new Color(37, 99, 235));
            addKpiCard(kpiSlide, new Rectangle(270, 110, 200, 130), "实际完工", String.valueOf(safe.finishQuantity()), new Color(16, 185, 129));
            addKpiCard(kpiSlide, new Rectangle(490, 110, 200, 130), "整体良率", blankFallback(safe.overallYieldRate()), new Color(14, 165, 233));
            addKpiCard(kpiSlide, new Rectangle(710, 110, 200, 130), "待处理安灯", String.valueOf(safe.openAndonCount()), new Color(245, 158, 11));
            addBox(kpiSlide, new Rectangle(50, 280, 860, 60),
                    "当前在线运行设备数：" + safe.onlineEquipmentCount() + " 台，数据来源：实时生产大屏快照。",
                    15, false, new Color(51, 65, 85));

            // 第 3 页：各工序产量对比表
            XSLFSlide tableSlide = ppt.createSlide(ppt.getSlideMasters().get(0).getLayout(SlideLayout.BLANK));
            addBox(tableSlide, new Rectangle(50, 32, 860, 44), "各工序生产与良率汇总", 24, true, new Color(15, 23, 42));
            List<ProcessSummaryRow> rows = safe.processRows() == null ? List.of() : safe.processRows();
            int maxRows = Math.min(rows.size(), 8);
            XSLFTable table = tableSlide.createTable(Math.max(1, maxRows) + 1, 6);
            table.setAnchor(new Rectangle(50, 95, 860, 380));
            String[] headers = {"工序编码", "工序名称", "投入量", "合格量", "不良量", "良率"};
            for (int c = 0; c < headers.length; c++) {
                stylePptCell(table.getRows().get(0).getCells().get(c), headers[c], true);
            }
            if (maxRows == 0) {
                stylePptCell(table.getRows().get(1).getCells().get(0), "-", false);
                stylePptCell(table.getRows().get(1).getCells().get(1), "暂无工序产量记录", false);
                for (int c = 2; c < 6; c++) {
                    stylePptCell(table.getRows().get(1).getCells().get(c), "-", false);
                }
            } else {
                for (int r = 0; r < maxRows; r++) {
                    ProcessSummaryRow item = rows.get(r);
                    XSLFTableRow row = table.getRows().get(r + 1);
                    stylePptCell(row.getCells().get(0), blankFallback(item.processCode()), false);
                    stylePptCell(row.getCells().get(1), blankFallback(item.processName()), false);
                    stylePptCell(row.getCells().get(2), String.valueOf(item.inputQuantity()), false);
                    stylePptCell(row.getCells().get(3), String.valueOf(item.goodQuantity()), false);
                    stylePptCell(row.getCells().get(4), String.valueOf(item.defectQuantity()), false);
                    stylePptCell(row.getCells().get(5), blankFallback(item.yieldRate()), false);
                }
            }

            // 第 4 页：异常亮点与改进建议
            XSLFSlide summarySlide = ppt.createSlide(ppt.getSlideMasters().get(0).getLayout(SlideLayout.BLANK));
            addBox(summarySlide, new Rectangle(50, 32, 860, 44), "异常跟踪与持续改进建议", 24, true, new Color(15, 23, 42));
            List<String> highlights = safe.highlights() == null || safe.highlights().isEmpty()
                    ? List.of("1. 产线整体运行平稳，请持续关注关键工序首件检验。",
                              "2. 建议针对高发不良项开展工装参数点检与工艺复核。",
                              "3. 借助实时大屏事件推送机制缩短安灯异常响应时长。")
                    : safe.highlights();
            XSLFTextBox box = summarySlide.createTextBox();
            box.setAnchor(new Rectangle(60, 105, 840, 360));
            box.clearText();
            for (String line : highlights) {
                XSLFTextParagraph p = box.addNewTextParagraph();
                p.setSpaceAfter(14.0);
                XSLFTextRun run = p.addNewTextRun();
                run.setText(line);
                run.setFontSize(16.0);
                run.setFontColor(new Color(30, 41, 59));
            }

            ppt.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new ServiceException(GlobalErrorCodeConstants.SYSTEM_ERROR, "生成 PPT 生产简报失败: " + ex.getMessage());
        }
    }

    private void buildOrderSheet(XSSFWorkbook workbook, List<WorkOrderProgressRow> orders,
                                 CellStyle titleStyle, CellStyle headerStyle, CellStyle bodyStyle,
                                 CellStyle numberStyle, CellStyle totalStyle) {
        Sheet sheet = workbook.createSheet("生产订单进度");
        Row titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(28);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("羽毛球 MES 生产订单进度汇总表");
        titleCell.setCellStyle(titleStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));

        Row headerRow = sheet.createRow(1);
        headerRow.setHeightInPoints(22);
        String[] headers = {"工单号", "产品名称", "批次号", "计划数量", "完工数量", "不良数量", "工单状态"};
        for (int c = 0; c < headers.length; c++) {
            Cell cell = headerRow.createCell(c);
            cell.setCellValue(headers[c]);
            cell.setCellStyle(headerStyle);
        }

        int rowIdx = 2;
        for (WorkOrderProgressRow order : orders) {
            Row row = sheet.createRow(rowIdx++);
            setTextCell(row, 0, blankFallback(order.workOrderNo()), bodyStyle);
            setTextCell(row, 1, blankFallback(order.productName()), bodyStyle);
            setTextCell(row, 2, blankFallback(order.batchNo()), bodyStyle);
            setNumericCell(row, 3, order.planQuantity(), numberStyle);
            setNumericCell(row, 4, order.finishQuantity(), numberStyle);
            setNumericCell(row, 5, order.defectQuantity(), numberStyle);
            setTextCell(row, 6, blankFallback(order.statusLabel()), bodyStyle);
        }

        Row totalRow = sheet.createRow(rowIdx);
        setTextCell(totalRow, 0, "合计", totalStyle);
        setTextCell(totalRow, 1, "", totalStyle);
        setTextCell(totalRow, 2, orders.size() + " 条", totalStyle);
        if (orders.isEmpty()) {
            setNumericCell(totalRow, 3, 0, totalStyle);
            setNumericCell(totalRow, 4, 0, totalStyle);
            setNumericCell(totalRow, 5, 0, totalStyle);
        } else {
            int lastDataExcelRow = rowIdx;
            setFormulaCell(totalRow, 3, "SUM(D3:D" + lastDataExcelRow + ")", totalStyle);
            setFormulaCell(totalRow, 4, "SUM(E3:E" + lastDataExcelRow + ")", totalStyle);
            setFormulaCell(totalRow, 5, "SUM(F3:F" + lastDataExcelRow + ")", totalStyle);
        }
        setTextCell(totalRow, 6, "", totalStyle);

        int[] widths = {20, 24, 18, 14, 14, 14, 14};
        for (int c = 0; c < widths.length; c++) {
            sheet.setColumnWidth(c, widths[c] * 256);
        }
    }

    private void buildWageSheet(XSSFWorkbook workbook, List<WageSummaryRow> wages,
                                CellStyle titleStyle, CellStyle headerStyle, CellStyle bodyStyle,
                                CellStyle numberStyle, CellStyle currencyStyle,
                                CellStyle totalStyle, CellStyle totalCurrencyStyle) {
        Sheet sheet = workbook.createSheet("计件工资汇总");
        Row titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(28);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("羽毛球 MES 计件工资结算汇总表");
        titleCell.setCellStyle(titleStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 5));

        Row headerRow = sheet.createRow(1);
        headerRow.setHeightInPoints(22);
        String[] headers = {"结算批次号", "结算周期", "合格数量", "不良数量", "实发总额(元)", "结算状态"};
        for (int c = 0; c < headers.length; c++) {
            Cell cell = headerRow.createCell(c);
            cell.setCellValue(headers[c]);
            cell.setCellStyle(headerStyle);
        }

        int rowIdx = 2;
        for (WageSummaryRow wage : wages) {
            Row row = sheet.createRow(rowIdx++);
            setTextCell(row, 0, blankFallback(wage.settlementNo()), bodyStyle);
            setTextCell(row, 1, blankFallback(wage.periodRange()), bodyStyle);
            setNumericCell(row, 2, wage.qualifiedQuantity(), numberStyle);
            setNumericCell(row, 3, wage.defectQuantity(), numberStyle);
            setNumericCell(row, 4, wage.totalAmountYuan(), currencyStyle);
            setTextCell(row, 5, blankFallback(wage.statusLabel()), bodyStyle);
        }

        Row totalRow = sheet.createRow(rowIdx);
        setTextCell(totalRow, 0, "合计", totalStyle);
        setTextCell(totalRow, 1, wages.size() + " 批", totalStyle);
        if (wages.isEmpty()) {
            setNumericCell(totalRow, 2, 0, totalStyle);
            setNumericCell(totalRow, 3, 0, totalStyle);
            setNumericCell(totalRow, 4, 0.0, totalCurrencyStyle);
        } else {
            int lastDataExcelRow = rowIdx;
            setFormulaCell(totalRow, 2, "SUM(C3:C" + lastDataExcelRow + ")", totalStyle);
            setFormulaCell(totalRow, 3, "SUM(D3:D" + lastDataExcelRow + ")", totalStyle);
            setFormulaCell(totalRow, 4, "SUM(E3:E" + lastDataExcelRow + ")", totalCurrencyStyle);
        }
        setTextCell(totalRow, 5, "", totalStyle);

        int[] widths = {22, 24, 14, 14, 16, 14};
        for (int c = 0; c < widths.length; c++) {
            sheet.setColumnWidth(c, widths[c] * 256);
        }
    }

    private CellStyle createTitleStyle(XSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 14);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private CellStyle createHeaderStyle(XSSFWorkbook wb) {
        CellStyle style = createBorderedBase(wb);
        Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    private CellStyle createBodyStyle(XSSFWorkbook wb) {
        CellStyle style = createBorderedBase(wb);
        style.setAlignment(HorizontalAlignment.LEFT);
        return style;
    }

    private CellStyle createNumberStyle(XSSFWorkbook wb, String format) {
        CellStyle style = createBorderedBase(wb);
        style.setAlignment(HorizontalAlignment.RIGHT);
        style.setDataFormat(wb.createDataFormat().getFormat(format));
        return style;
    }

    private CellStyle createTotalStyle(XSSFWorkbook wb, String format) {
        CellStyle style = createNumberStyle(wb, format);
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle createBorderedBase(XSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private void setTextCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setNumericCell(Row row, int col, double value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setFormulaCell(Row row, int col, String formula, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellFormula(formula);
        cell.setCellStyle(style);
    }

    private void setCellText(XWPFTableRow row, int col, String text, boolean bold) {
        XWPFParagraph paragraph = row.getCell(col).getParagraphs().get(0);
        XWPFRun run = paragraph.createRun();
        run.setBold(bold);
        run.setFontSize(10);
        run.setText(text);
    }

    private void addBox(XSLFSlide slide, Rectangle anchor, String text, double fontSize, boolean bold, Color color) {
        XSLFTextBox box = slide.createTextBox();
        box.setAnchor(anchor);
        box.clearText();
        XSLFTextParagraph p = box.addNewTextParagraph();
        XSLFTextRun run = p.addNewTextRun();
        run.setText(text);
        run.setFontSize(fontSize);
        run.setBold(bold);
        run.setFontColor(color);
    }

    private void addKpiCard(XSLFSlide slide, Rectangle anchor, String label, String value, Color accentColor) {
        XSLFAutoShape card = slide.createAutoShape();
        card.setAnchor(anchor);
        card.setFillColor(new Color(248, 250, 252));
        card.setLineColor(accentColor);
        card.setLineWidth(1.5);
        card.clearText();

        XSLFTextParagraph p1 = card.addNewTextParagraph();
        XSLFTextRun r1 = p1.addNewTextRun();
        r1.setText(label);
        r1.setFontSize(13.0);
        r1.setFontColor(new Color(100, 116, 139));

        XSLFTextParagraph p2 = card.addNewTextParagraph();
        p2.setSpaceBefore(12.0);
        XSLFTextRun r2 = p2.addNewTextRun();
        r2.setText(value);
        r2.setFontSize(26.0);
        r2.setBold(true);
        r2.setFontColor(accentColor);
    }

    private void stylePptCell(XSLFTableCell cell, String text, boolean header) {
        cell.setFillColor(header ? new Color(30, 64, 175) : new Color(248, 250, 252));
        cell.clearText();
        XSLFTextParagraph p = cell.addNewTextParagraph();
        XSLFTextRun run = p.addNewTextRun();
        run.setText(text);
        run.setFontSize(11.0);
        run.setBold(header);
        run.setFontColor(header ? Color.WHITE : new Color(30, 41, 59));
    }

    private String blankFallback(String text) {
        return StringUtils.defaultIfBlank(text, "-");
    }
}
