/**
 * Copyright 2021 Jan Lolling jan.lolling@gmail.com
 * 
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package de.jlo.talendcomp.google.sheet;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class TypeUtil {
	
	private static final Pattern NUMBER_PATTERN = Pattern.compile("[+-]?(\\d+(\\.\\d*)?|\\d{1,3}(,\\d{3})+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?");
	private final Map<String, DecimalFormat> numberformatMap = new HashMap<String, DecimalFormat>();
	private SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS");
	
	public TypeUtil() {}
	
	public DecimalFormat getNumberFormat(String localeStr) {
		if (localeStr == null || localeStr.trim().isEmpty()) {
			localeStr = "en_UK";
		}
		DecimalFormat nf = numberformatMap.get(localeStr);
		if (nf == null) {
			Locale locale = new Locale(localeStr);
			nf = (DecimalFormat) NumberFormat.getInstance(locale);
			numberformatMap.put(localeStr, nf);
		}
		return nf;
	}
	
	/**
	 * Parses the whole text as number and fails if this is not possible.
	 * Without a locale the decimal separator is a dot and commas are only accepted as thousands separators
	 * @param value the text
	 * @param localeStr optional locale
	 * @return the number, never null
	 * @throws Exception if the text is not a number
	 */
	private BigDecimal parseNumber(String value, String localeStr) throws Exception {
		String text = value.trim();
		if (localeStr == null || localeStr.trim().isEmpty()) {
			if (NUMBER_PATTERN.matcher(text).matches()) {
				return new BigDecimal(text.replace(",", ""));
			}
		} else {
			DecimalFormat decfrm = getNumberFormat(localeStr);
			decfrm.setParseBigDecimal(true);
			ParsePosition pp = new ParsePosition(0);
			Number number = decfrm.parse(text, pp);
			if (number instanceof BigDecimal && pp.getIndex() == text.length()) {
				return (BigDecimal) number;
			}
		}
		throw new Exception("Cannot convert: \"" + value + "\" into a number");
	}
	
	/**
	 * Takes care a number fits into the integer type, otherwise it would be silently changed into another number.
	 * Decimals are allowed, they will be cut off.
	 */
	private Number checkRange(Number value, long min, long max, String typeName) throws Exception {
		BigDecimal number = null;
		try {
			number = new BigDecimal(value.toString());
		} catch (NumberFormatException e) {
			throw new Exception("Cannot convert: " + value + " into " + typeName, e); // NaN or Infinity
		}
		if (number.compareTo(BigDecimal.valueOf(min).subtract(BigDecimal.ONE)) <= 0 
				|| number.compareTo(BigDecimal.valueOf(max).add(BigDecimal.ONE)) >= 0) {
			throw new Exception("Cannot convert: " + value + " into " + typeName + ", the value is out of range");
		}
		return value;
	}
	
	/**
	 * Without a locale the number is formatted as plain number: dot as decimal separator,
	 * no thousands separators, not rounded and without trailing zeros
	 */
	private String formatNumber(Number value, String localeStr) {
		if (localeStr != null && localeStr.trim().isEmpty() == false) {
			return getNumberFormat(localeStr).format(value);
		}
		String text = value.toString();
		if (NUMBER_PATTERN.matcher(text).matches() == false) {
			return text; // NaN or Infinity
		}
		BigDecimal number = new BigDecimal(text);
		if (number.signum() == 0) {
			return "0";
		}
		return number.stripTrailingZeros().toPlainString();
	}
	
	public Object convertToDatatype(String value, String dataType, String options) throws Exception {
		if ("String".equals(dataType)) {
			if (value == null || value.isEmpty()) {
				return null;
			} else {
				return value;
			}
		} else if ("Integer".equals(dataType)) {
			return convertToInteger(value, options);
		} else if ("Boolean".equals(dataType)) {
			return convertToBoolean(value);
		} else if ("Date".equals(dataType)) {
			return convertToDate(value, options, null);
		} else if ("BigDecimal".equals(dataType)) {
			return convertToBigDecimal(value, options);
		} else if ("Double".equals(dataType)) {
			return convertToDouble(value, options);
		} else if ("Float".equals(dataType)) {
			return convertToFloat(value, options);
		} else if ("Long".equals(dataType)) {
			return convertToLong(value, options);
		} else if ("Short".equals(dataType)) {
			return convertToShort(value, options);
		} else if ("Character".equals(dataType)) {
			return convertToChar(value, options);
		} else {
			throw new Exception("Unsupported dataType:" + dataType);
		}
	}
	
	public Boolean convertToBoolean(String value) throws Exception {
		if (value == null) {
			return null;
		}
		value = value.toLowerCase();
		if ("true".equals(value)) {
			return Boolean.TRUE;
		} else if ("false".equals(value)) {
			return Boolean.FALSE;
		} else if ("t".equals(value)) {
			return Boolean.TRUE;
		} else if ("f".equals(value)) {
			return Boolean.FALSE;
		} else if ("1".equals(value)) {
			return Boolean.TRUE;
		} else if ("0".equals(value)) {
			return Boolean.FALSE;
		} else if ("yes".equals(value)) {
			return Boolean.TRUE;
		} else if ("y".equals(value)) {
			return Boolean.TRUE;
		} else if ("sí".equals(value)) {
			return Boolean.TRUE;
		} else if ("да".equals(value)) {
			return Boolean.TRUE;
		} else if ("no".equals(value)) {
			return Boolean.FALSE;
		} else if ("нет".equals(value)) {
			return Boolean.FALSE;
		} else if ("n".equals(value)) {
			return Boolean.FALSE;
		} else if ("ja".equals(value)) {
			return Boolean.TRUE;
		} else if ("j".equals(value)) {
			return Boolean.TRUE;
		} else if ("nein".equals(value)) {
			return Boolean.FALSE;
		} else if ("oui".equals(value)) {
			return Boolean.TRUE;
		} else if ("non".equals(value)) {
			return Boolean.FALSE;
		} else if ("ok".equals(value)) {
			return Boolean.TRUE;
		} else if ("x".equals(value)) {
			return Boolean.TRUE;
		} else if ("-".equals(value)) {
			return Boolean.FALSE;
		} else if (value != null) {
			return Boolean.FALSE;
		} else {
			return null;
		}
	}

	public Boolean convertToBoolean(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return convertToBoolean(valueStr);
		} else if (value instanceof Boolean) {
			return (Boolean) value;
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return valueNum.longValue() > 0;
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Boolean");
		} else {
			return null;
		}
	}

	/**
	 * concerts the string format into a Date
	 * @param value
	 * @param pattern
	 * @return the resulting Date
	 */
	public Date convertToDate(Object value, String pattern, Locale local) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			try {
				return GenericDateUtil.parseDate(valueStr, local, pattern);
			} catch (Throwable t) {
				throw new Exception("Failed to convert string to date:" + t.getMessage(), t);
			}
		} else if (value instanceof Date) {
			return (Date) value;
		} else if (value instanceof LocalDate) {
			return Date.from(((LocalDate) value).atStartOfDay(ZoneId.systemDefault()).toInstant());
		} else if (value instanceof LocalDateTime) {
			return Date.from(((LocalDateTime) value).atZone(ZoneId.systemDefault()).toInstant());
		} else if (value instanceof ZonedDateTime) {
			return Date.from(((ZonedDateTime) value).toInstant());
		} else if (value instanceof OffsetDateTime) {
			return Date.from(((OffsetDateTime) value).toInstant());
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Date");
		} else {
			return null;
		}
	}
	
	public String convertToString(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return (String) value;
		} else if (value instanceof Number) {
			return formatNumber((Number) value, locale);
		} else if (value instanceof Date) {
			return sdf.format((Date) value);
		} else if (value != null) {
			return String.valueOf(value);
		} else {
			return null;
		}
	}

	public Character convertToChar(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return valueStr.charAt(0);
		} else if (value instanceof Character) {
			return (Character) value;
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Character");
		} else {
			return null;
		}
	}

	public Byte convertToByte(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return checkRange(parseNumber(valueStr, locale), Byte.MIN_VALUE, Byte.MAX_VALUE, "Byte").byteValue();
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return checkRange(valueNum, Byte.MIN_VALUE, Byte.MAX_VALUE, "Byte").byteValue();
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Byte");
		} else {
			return null;
		}
	}

	public Double convertToDouble(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return parseNumber(valueStr, locale).doubleValue();
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return valueNum.doubleValue();
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Double");
		} else {
			return null;
		}
	}

	public Integer convertToInteger(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return checkRange(parseNumber(valueStr, locale), Integer.MIN_VALUE, Integer.MAX_VALUE, "Integer").intValue();
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return checkRange(valueNum, Integer.MIN_VALUE, Integer.MAX_VALUE, "Integer").intValue();
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Integer");
		} else {
			return null;
		}
	}

	public Short convertToShort(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return checkRange(parseNumber(valueStr, locale), Short.MIN_VALUE, Short.MAX_VALUE, "Short").shortValue();
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return checkRange(valueNum, Short.MIN_VALUE, Short.MAX_VALUE, "Short").shortValue();
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Short");
		} else {
			return null;
		}
	}

	public Float convertToFloat(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return parseNumber(valueStr, locale).floatValue();
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return valueNum.floatValue();
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Float");
		} else {
			return null;
		}
	}

	public Long convertToLong(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return checkRange(parseNumber(valueStr, locale), Long.MIN_VALUE, Long.MAX_VALUE, "Long").longValue();
		} else if (value instanceof Number) {
			Number valueNum = (Number) value;
			return checkRange(valueNum, Long.MIN_VALUE, Long.MAX_VALUE, "Long").longValue();
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into Long");
		} else {
			return null;
		}
	}

	public BigDecimal convertToBigDecimal(Object value, String locale) throws Exception {
		if (value instanceof String) {
			String valueStr = (String) value;
			if (valueStr.isEmpty()) {
				return null;
			}
			return parseNumber(valueStr, locale);
		} else if (value instanceof BigDecimal) {
			return (BigDecimal) value;
		} else if (value instanceof Number) {
			// use the decimal representation, new BigDecimal(0.1d) would provide 0.1000000000000000055...
			return new BigDecimal(value.toString());
		} else if (value != null) {
			throw new Exception("Cannot convert: " + value + " of type: " + value.getClass().getName() + " into BigDecimal");
		} else {
			return null;
		}
	}

	public double roundScale(double value, int scale) {
    	double d = Math.pow(10, scale);
        return Math.round(value * d) / d;
    }
 
}
