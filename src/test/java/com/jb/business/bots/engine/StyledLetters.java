package com.jb.business.bots.engine;

/**
 * Writes a text in the bold sans-serif letters and digits of the LinkedIn posts (Unicode block of the mathematical
 * alphanumeric symbols), keeping the other characters. A class of its own: a helper in a test class would load that class,
 * whose static block remakes the dependency injection with its own fakes.
 */
final class StyledLetters {

	private StyledLetters() {}

	/**
	 * The text in styled letters.
	 * @param text the plain text
	 * @return the same text with the letters and digits styled
	 */
	static String of(String text) {
		StringBuilder styledText = new StringBuilder();
		text.codePoints().forEach(codePoint -> styledText.appendCodePoint(styledCodePoint(codePoint)));
		String styled = styledText.toString();
		return styled;
	}

	private static int styledCodePoint(int codePoint) {
		if (codePoint >= 'A' && codePoint <= 'Z') {
			return 0x1D5D4 + codePoint - 'A';
		}
		if (codePoint >= 'a' && codePoint <= 'z') {
			return 0x1D5EE + codePoint - 'a';
		}
		if (codePoint >= '0' && codePoint <= '9') {
			return 0x1D7EC + codePoint - '0';
		}
		return codePoint;
	}
}
