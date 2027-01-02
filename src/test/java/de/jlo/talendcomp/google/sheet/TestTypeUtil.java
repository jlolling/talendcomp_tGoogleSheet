package de.jlo.talendcomp.google.sheet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.TimeZone;

import org.junit.Test;

public class TestTypeUtil {

	private final TypeUtil util = new TypeUtil();

	private static String format(Date date) {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
	}

	private String parseDate(String text, String pattern) throws Exception {
		return format(util.convertToDate(text, pattern, null));
	}

	@Test
	public void testNumberToString() throws Exception {
		assertEquals("12345.6789", util.convertToString(12345.6789d, null));
		assertEquals("1234567", util.convertToString(1234567, null));
		assertEquals("5", util.convertToString(5.0d, null));
		assertEquals("100", util.convertToString(new BigDecimal("100.00"), null));
		assertEquals("0", util.convertToString(0.0d, null));
		assertEquals("-0.00001", util.convertToString(-0.00001d, null));
		assertEquals("10000000000", util.convertToString(1e10d, null));
		assertEquals("NaN", util.convertToString(Double.NaN, null));
	}

	@Test
	public void testStringToNumber() throws Exception {
		assertEquals(Integer.valueOf(12), util.convertToInteger("12", null));
		assertEquals(Integer.valueOf(1234), util.convertToInteger("1,234", null));
		assertEquals(Long.valueOf(-5), util.convertToLong(" -5 ", null));
		assertEquals(Double.valueOf(1.5), util.convertToDouble("1.5", null));
		assertEquals(Float.valueOf(0.5f), util.convertToFloat(".5", null));
		assertEquals(Short.valueOf((short) 7), util.convertToShort("7", null));
		assertEquals(Byte.valueOf((byte) 7), util.convertToByte("7", null));
		assertEquals(new BigDecimal("1234.50"), util.convertToBigDecimal("1,234.50", null));
		assertNull(util.convertToBigDecimal("", null));
		assertEquals(Double.valueOf(1.5), util.convertToDouble("1,5", "de"));
	}

	@Test
	public void testNotANumberFails() {
		for (String text : new String[] {"abc", "12abc", "1,5", "1.2.3", "-", " "}) {
			assertThrows(text, Exception.class, () -> util.convertToInteger(text, null));
			assertThrows(text, Exception.class, () -> util.convertToLong(text, null));
			assertThrows(text, Exception.class, () -> util.convertToShort(text, null));
			assertThrows(text, Exception.class, () -> util.convertToByte(text, null));
			assertThrows(text, Exception.class, () -> util.convertToDouble(text, null));
			assertThrows(text, Exception.class, () -> util.convertToFloat(text, null));
			assertThrows(text, Exception.class, () -> util.convertToBigDecimal(text, null));
		}
		assertThrows(Exception.class, () -> util.convertToDouble("1,5x", "de"));
	}

	@Test
	public void testNumberToBigDecimal() throws Exception {
		assertEquals(new BigDecimal("0.1"), util.convertToBigDecimal(0.1d, null));
		assertEquals(new BigDecimal("0.1"), util.convertToBigDecimal(0.1f, null));
		assertEquals(new BigDecimal("42"), util.convertToBigDecimal(42L, null));
	}

	@Test
	public void testBoolean() throws Exception {
		assertEquals(Boolean.TRUE, util.convertToBoolean("t", null));
		assertEquals(Boolean.FALSE, util.convertToBoolean("f", null));
	}

	@Test
	public void testStringToDate() throws Exception {
		assertEquals("2024-12-25 00:00:00", parseDate("25/12/2024", null));
		assertEquals("2024-12-25 00:00:00", parseDate("2024-12-25", "dd-MM-yyyy"));
		assertEquals("2024-12-25 00:00:00", parseDate("25.12.2024", null));
		assertEquals("2024-12-25 00:00:00", parseDate("25.12.24", null));
		assertEquals("2024-12-25 00:00:00", parseDate("20241225", null));
		assertEquals("0001-01-01 00:00:00", parseDate("0001-01-01", null));
		assertEquals("2024-12-25 10:15:30", parseDate("2024-12-25 10:15:30", null));
		assertEquals("2024-12-25 10:15:30", parseDate("2024-12-25T10:15:30", null));
		assertEquals("2024-12-25 10:15:30", parseDate("2024-12-25 10:15:30", "yyyy-MM-dd HH:mm:ss"));
		assertThrows(Exception.class, () -> parseDate("31.02.2024", "dd.MM.yyyy"));
	}

	@Test
	public void testStringToDateWithoutSeconds() throws Exception {
		assertEquals("2024-12-25 12:30:00", parseDate("2024-12-25 12:30", null));
		assertEquals("2024-12-25 09:30:00", parseDate("2024-12-25 9:30", null));
		assertEquals("2024-12-25 12:30:00", parseDate("2024-12-25T12:30", null));
		assertEquals("2024-12-25 12:30:00", parseDate("25.12.2024 12:30", "dd.MM.yyyy"));
		assertEquals("2024-12-25 12:30:00", parseDate("2024-12-25 1230", null));
		assertEquals("2024-12-25 12:30:45", parseDate("2024-12-25 123045", null));
		assertEquals("2024-12-25 14:30:00", parseDate("2024-12-25 02:30 PM", null));
		// a duration is still minutes and seconds
		assertEquals(750000L, GenericDateUtil.parseDuration("12:30").getTime());
	}

	private void assertInstant(String expected, String text, String pattern) throws Exception {
		assertEquals(text + " pattern: " + pattern, Instant.parse(expected), util.convertToDate(text, pattern, null).toInstant());
	}

	@Test
	public void testStringToDateWithTimeZone() throws Exception {
		TimeZone defaultZone = TimeZone.getDefault();
		try {
			for (String zone : new String[] {"Europe/Berlin", "UTC", "America/New_York"}) {
				TimeZone.setDefault(TimeZone.getTimeZone(zone));
				TestTypeUtil t = new TestTypeUtil();
				String utc = "2024-12-25T10:15:30Z";
				t.assertInstant(utc, "2024-12-25T10:15:30Z", null);
				t.assertInstant(utc, "2024-12-25T10:15:30Z", "yyyy-MM-dd");
				t.assertInstant(utc, "2024-12-25T10:15:30Z", "yyyy-MM-dd'T'HH:mm:ss");
				t.assertInstant(utc, "2024-12-25T10:15:30Z", "yyyy-MM-dd'T'HH:mm:ss'Z'");
				t.assertInstant(utc, "2024-12-25T15:15:30+05:00", "yyyy-MM-dd'T'HH:mm:ssXXX");
				t.assertInstant(utc, "2024-12-25T15:15:30+05:00", null);
				t.assertInstant(utc, "2024-12-25T05:15:30-0500", null);
				t.assertInstant(utc, "2024-12-25T15:15:30+05", null);
				t.assertInstant(utc, "2024-12-25T11:15:30+01:00[Europe/Berlin]", null);
				t.assertInstant(utc, "2024-12-25T11:15:30@Europe/Berlin", null);
				t.assertInstant(utc, "2024-12-25 10:15:30 UTC", null);
				t.assertInstant(utc, "25.12.2024 15:15:30 +05:00", "dd.MM.yyyy");
				t.assertInstant("2024-12-25T10:15:30.500Z", "2024-12-25T10:15:30.5Z", null);
				t.assertInstant("2024-12-25T10:15:30.123Z", "2024-12-25T10:15:30.123456789Z", null);
				t.assertInstant("2024-12-25T10:15:00Z", "2024-12-25T10:15Z", null);
				t.assertInstant("2024-12-24T23:00:00Z", "2024-12-25T00:00:00+01:00", null);
				// without time zone it is still the local time
				assertEquals("2024-12-25 10:15:30", t.parseDate("2024-12-25T10:15:30", null));
			}
			assertThrows(Exception.class, () -> util.convertToDate("2024-12-25T10:15:30+25:00", null, null));
			assertThrows(Exception.class, () -> util.convertToDate("2024-12-25T10:15:30@Europe/Nowhere", null, null));
		} finally {
			TimeZone.setDefault(defaultZone);
		}
	}

	@Test
	public void testOutOfRangeFails() throws Exception {
		assertEquals(Integer.valueOf(Integer.MAX_VALUE), util.convertToInteger("2147483647", null));
		assertEquals(Integer.valueOf(Integer.MIN_VALUE), util.convertToInteger(-2147483648L, null));
		assertEquals(Long.valueOf(Long.MAX_VALUE), util.convertToLong("9223372036854775807", null));
		assertEquals(Integer.valueOf(12), util.convertToInteger(12.7d, null));
		for (Object value : new Object[] {"99999999999", 2147483648L, -2147483649L, 1e10d, Double.NaN, Double.POSITIVE_INFINITY}) {
			assertThrows(String.valueOf(value), Exception.class, () -> util.convertToInteger(value, null));
		}
		assertThrows(Exception.class, () -> util.convertToLong("9223372036854775808", null));
		assertThrows(Exception.class, () -> util.convertToLong(1e19d, null));
		assertThrows(Exception.class, () -> util.convertToShort(32768, null));
		assertThrows(Exception.class, () -> util.convertToByte(128, null));
	}

	@Test
	public void testPatternDoesNotInfluenceOtherColumns() throws Exception {
		assertEquals("2024-05-04 00:00:00", parseDate("04/05/2024", "dd/MM/yyyy"));
		assertEquals("2024-04-05 00:00:00", parseDate("04/05/2024", null));
	}

	@Test
	public void testJavaTimeToDate() throws Exception {
		assertEquals("2024-12-25 00:00:00", format(util.convertToDate(LocalDate.of(2024, 12, 25), null, null)));
		assertEquals("2024-12-25 10:15:00", format(util.convertToDate(LocalDateTime.of(2024, 12, 25, 10, 15), null, null)));
		ZonedDateTime zdt = ZonedDateTime.parse("2024-12-25T10:15:00+05:00");
		assertEquals(Date.from(zdt.toInstant()), util.convertToDate(zdt, null, null));
		assertEquals(Date.from(zdt.toInstant()), util.convertToDate(zdt.toOffsetDateTime(), null, null));
	}

}
