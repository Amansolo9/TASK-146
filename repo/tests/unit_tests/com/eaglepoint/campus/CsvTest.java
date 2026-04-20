package com.eaglepoint.campus;

import com.eaglepoint.campus.io.Csv;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class CsvTest {
    @Test public void parseSimple() {
        List<String> got = Csv.parseLine("a,b,c");
        assertEquals(Arrays.asList("a","b","c"), got);
    }
    @Test public void parseQuotedWithComma() {
        List<String> got = Csv.parseLine("\"a,b\",c");
        assertEquals(Arrays.asList("a,b","c"), got);
    }
    @Test public void escapedQuote() {
        List<String> got = Csv.parseLine("\"a\"\"b\",c");
        assertEquals(Arrays.asList("a\"b","c"), got);
    }
    @Test public void writeWithQuoting() {
        assertEquals("\"a,b\",c", Csv.writeLine(Arrays.asList("a,b","c")));
    }
}
