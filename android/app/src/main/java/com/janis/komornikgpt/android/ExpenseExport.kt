package com.janis.komornikgpt.android

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

internal suspend fun exportExpenses(context: Context, groups: List<GroupExpenses>): Uri =
    withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File.createTempFile("Wydatki-", ".xlsx", directory)
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            zip.xml(
                "[Content_Types].xml", """
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>
            """
            )
            zip.xml(
                "_rels/.rels", """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
            """
            )
            zip.xml(
                "xl/workbook.xml", """
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="Wydatki" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
            """
            )
            zip.xml(
                "xl/_rels/workbook.xml.rels", """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>
            """
            )
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.writeText("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
            zip.writeText(
                row(
                    listOf(
                        "Grupa",
                        "Opis",
                        "Kategoria",
                        "Data",
                        "Płatnik",
                        "Kwota",
                        "Waluta",
                        "Uczestnicy",
                        "Status"
                    )
                )
            )
            groups.flatMap { group -> group.expenses.map { group.name to it } }
                .sortedByDescending { (_, expense) -> expense.date }.forEach { (groupName, expense) ->
                    val shares = expense.splits.joinToString("\n") { split ->
                        "${split.name}: ${split.amount.toPlainString()} ${expense.currency}"
                    }
                    zip.writeText(
                        row(
                            listOf(
                                groupName, expense.description, expenseCategories[expense.category].orEmpty(),
                                expense.date.toLocalDate().toString(), expense.payer, expense.amount,
                                expense.currency, shares, if (expense.paid) "Rozliczony" else "Nierozliczony"
                            ),
                        )
                    )
                }
            zip.writeText("</sheetData></worksheet>")
            zip.closeEntry()
        }
        FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
    }

private fun row(values: List<Any>): String = values.joinToString(prefix = "<row>", separator = "", postfix = "</row>") {
    if (it is java.math.BigDecimal && it.precision() <= 15) "<c><v>${it.toPlainString()}</v></c>"
    else {
        val value = if (it is java.math.BigDecimal) it.toPlainString() else it.toString()
        "<c t=\"inlineStr\"><is><t xml:space=\"preserve\">${escapeXml(value)}</t></is></c>"
    }
}

private fun escapeXml(text: String): String = buildString {
    text.forEach {
        when (it) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '\t', '\n', '\r' -> append(it)
            else -> if (it >= ' ' && it != '\uFFFE' && it != '\uFFFF') append(it)
        }
    }
}

private fun ZipOutputStream.xml(path: String, contents: String) {
    putNextEntry(ZipEntry(path))
    writeText(contents.trimIndent())
    closeEntry()
}

private fun ZipOutputStream.writeText(contents: String) = write(contents.toByteArray(Charsets.UTF_8))
