package com.minegociobelleza

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportTest {
    @Test fun neutraliza_formulas_csv_y_conserva_el_escape() {
        assertEquals("\"'=1+1\"", celdaCsv("=1+1"))
        assertEquals("\"'  @SUM(A1:A2)\"", celdaCsv("  @SUM(A1:A2)"))
        assertEquals("\"'\t+1\"", celdaCsv("\t+1"))
        assertEquals("\"Ana \"\"La Jefa\"\"\"", celdaCsv("Ana \"La Jefa\""))
    }
}
