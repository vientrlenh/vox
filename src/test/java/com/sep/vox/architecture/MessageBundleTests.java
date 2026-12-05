package com.sep.vox.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sep.vox.domain.message.MessageKey;

class MessageBundleTests {

    private static final String ENGLISH_BUNDLE = "/messages.properties";
    private static final String VIETNAMESE_BUNDLE = "/messages_vi.properties";
    private static final Path MESSAGE_PACKAGE_SOURCES = Path.of("src/main/java/com/sep/vox/domain/message");
    private static final String VALIDATION_KEY_PREFIX = "validation.";
    private static final String KNOWN_KEY = "common.internal";
    private static final String KNOWN_KEY_VIETNAMESE_TEXT = "\u0110\u00e3 x\u1ea3y ra l\u1ed7i";

    @Test
    @DisplayName("every English key has a Vietnamese key")
    void everyEnglishKeyHasAVietnameseKey() throws IOException {
        assertThat(BundleGate.keysMissingInVietnamese(english(), vietnamese())).isEmpty();
    }

    @Test
    @DisplayName("the parity gate names the key a broken Vietnamese fixture lacks")
    void parity_gate_names_the_key_missing_from_a_broken_fixture() throws IOException {
        Properties broken = vietnamese();
        broken.remove(KNOWN_KEY);

        assertThat(BundleGate.keysMissingInVietnamese(english(), broken)).containsExactly(KNOWN_KEY);
    }

    @Test
    @DisplayName("every MessageKey constant exists in the English bundle")
    void everyMessageKeyConstantExistsInEnglish() throws Exception {
        assertThat(BundleGate.constantsMissingInEnglish(english(), messageKeyConstants())).isEmpty();
    }

    @Test
    @DisplayName("the constant gate names a constant absent from the English bundle")
    void constant_gate_names_a_constant_absent_from_english() throws Exception {
        Set<String> constants = messageKeyConstants();
        constants.add("common.not-in-the-bundle");

        assertThat(BundleGate.constantsMissingInEnglish(english(), constants)).containsExactly("common.not-in-the-bundle");
    }

    @Test
    @DisplayName("every English key has a constant or is a validation key")
    void everyEnglishKeyHasAConstantOrIsAValidationKey() throws Exception {
        assertThat(BundleGate.orphanEnglishKeys(english(), messageKeyConstants())).isEmpty();
    }

    @Test
    @DisplayName("the orphan gate lists an English key with no constant and exempts validation keys")
    void orphan_gate_lists_unreferenced_keys_but_exempts_validation_keys() throws Exception {
        Properties withExtras = english();
        withExtras.setProperty("common.orphan", "Orphan");
        withExtras.setProperty(VALIDATION_KEY_PREFIX + "anything", "Exempt");

        assertThat(BundleGate.orphanEnglishKeys(withExtras, messageKeyConstants())).containsExactly("common.orphan");
    }

    @Test
    @DisplayName("placeholder sets are equal between the two languages")
    void placeholderCountsMatchBetweenLanguages() throws IOException {
        assertThat(BundleGate.placeholderMismatches(english(), vietnamese())).isEmpty();
    }

    @Test
    @DisplayName("the placeholder gate fails a key where Vietnamese drops or adds a placeholder")
    void placeholder_gate_fails_dropped_and_added_placeholders() throws IOException {
        Properties dropped = vietnamese();
        dropped.setProperty("common.unsupported-media-type", "Khong co gia tri");
        Properties added = vietnamese();
        added.setProperty("common.internal", "Loi {0}");

        assertThat(BundleGate.placeholderMismatches(english(), dropped)).containsExactly("common.unsupported-media-type");
        assertThat(BundleGate.placeholderMismatches(english(), added)).containsExactly("common.internal");
    }

    @Test
    @DisplayName("no bundle value is blank")
    void noValueIsBlank() throws IOException {
        assertThat(BundleGate.blankValues(english())).isEmpty();
        assertThat(BundleGate.blankValues(vietnamese())).isEmpty();
    }

    @Test
    @DisplayName("the blank gate catches empty and whitespace-only values but accepts one character")
    void blank_gate_catches_empty_and_whitespace_but_accepts_one_character() {
        Properties values = new Properties();
        values.setProperty("a.empty", "");
        values.setProperty("a.spaces", "   ");
        values.setProperty("a.one", "x");

        assertThat(BundleGate.blankValues(values)).containsExactlyInAnyOrder("a.empty", "a.spaces");
    }

    @Test
    @DisplayName("the Vietnamese bundle is UTF-8 with real diacritics")
    void vietnameseFileIsUtf8WithDiacritics() throws IOException {
        assertThat(BundleGate.encodingProblems(bundleBytes(VIETNAMESE_BUNDLE))).isEmpty();
        assertThat(vietnamese().getProperty(KNOWN_KEY)).isEqualTo(KNOWN_KEY_VIETNAMESE_TEXT);
    }

    @Test
    @DisplayName("the encoding gate flags unicode escapes and bytes that are not UTF-8")
    void encoding_gate_flags_unicode_escapes_and_invalid_utf8() {
        byte[] escaped = "common.internal=\\u0110\\u00e3".getBytes(StandardCharsets.UTF_8);
        byte[] latin1 = "common.internal=\u0110\u00e3".getBytes(StandardCharsets.ISO_8859_1);

        assertThat(BundleGate.encodingProblems(escaped)).isNotEmpty();
        assertThat(BundleGate.encodingProblems(latin1)).isNotEmpty();
    }

    @Test
    @DisplayName("every bundle value survives MessageFormat with apostrophes intact")
    void every_bundle_value_survives_message_format_with_apostrophes_intact() throws IOException {
        assertThat(BundleGate.messageFormatProblems(english())).isEmpty();
        assertThat(BundleGate.messageFormatProblems(vietnamese())).isEmpty();
    }

    @Test
    @DisplayName("the MessageFormat gate flags a swallowed apostrophe and an invalid pattern")
    void message_format_gate_flags_swallowed_apostrophe_and_invalid_pattern() {
        Properties values = new Properties();
        values.setProperty("a.swallowed", "It's {0}");
        values.setProperty("a.doubled", "It''s {0}");
        values.setProperty("a.invalid", "Broken {0");

        assertThat(BundleGate.messageFormatProblems(values)).containsExactlyInAnyOrder("a.swallowed", "a.invalid");
    }

    private static Properties english() throws IOException {
        return load(ENGLISH_BUNDLE);
    }

    private static Properties vietnamese() throws IOException {
        return load(VIETNAMESE_BUNDLE);
    }

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = new InputStreamReader(MessageBundleTests.class.getResourceAsStream(resource), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private static byte[] bundleBytes(String resource) throws IOException {
        try (InputStream stream = MessageBundleTests.class.getResourceAsStream(resource)) {
            return stream.readAllBytes();
        }
    }

    private static Set<String> messageKeyConstants() throws Exception {
        Set<String> keys = new TreeSet<>();
        for (Class<?> holder : messageHolders()) {
            for (Field field : holder.getDeclaredFields()) {
                if (isMessageKeyConstant(field)) {
                    keys.add(((MessageKey) field.get(null)).key());
                }
            }
        }
        return keys;
    }

    private static boolean isMessageKeyConstant(Field field) {
        int modifiers = field.getModifiers();
        return field.getType() == MessageKey.class && Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers)
            && Modifier.isFinal(modifiers);
    }

    private static List<Class<?>> messageHolders() throws Exception {
        List<Class<?>> holders = new ArrayList<>();
        try (Stream<Path> files = Files.list(MESSAGE_PACKAGE_SOURCES)) {
            for (String name : files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith("Messages.java")).sorted().toList()) {
                holders.add(Class.forName("com.sep.vox.domain.message." + name.replace(".java", "")));
            }
        }
        return holders;
    }

    private static final class BundleGate {
        private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)");
        private static final Pattern UNICODE_ESCAPE = Pattern.compile("\\\\u[0-9a-fA-F]{4}");
        private static final Object[] DUMMY_ARGUMENTS = {"ARG0", "ARG1", "ARG2", "ARG3"};

        private BundleGate() {
        }

        static List<String> keysMissingInVietnamese(Properties english, Properties vietnamese) {
            return sortedKeys(english).stream().filter(key -> !vietnamese.containsKey(key)).toList();
        }

        static List<String> constantsMissingInEnglish(Properties english, Set<String> constants) {
            return constants.stream().filter(key -> !english.containsKey(key)).sorted().toList();
        }

        static List<String> orphanEnglishKeys(Properties english, Set<String> constants) {
            return sortedKeys(english).stream()
                .filter(key -> !constants.contains(key) && !key.startsWith(VALIDATION_KEY_PREFIX))
                .toList();
        }

        static List<String> placeholderMismatches(Properties english, Properties vietnamese) {
            return sortedKeys(english).stream()
                .filter(vietnamese::containsKey)
                .filter(key -> !placeholders(english.getProperty(key)).equals(placeholders(vietnamese.getProperty(key))))
                .toList();
        }

        static List<String> blankValues(Properties bundle) {
            return sortedKeys(bundle).stream().filter(key -> bundle.getProperty(key).isBlank()).toList();
        }

        static List<String> encodingProblems(byte[] bundleBytes) {
            List<String> problems = new ArrayList<>();
            try {
                String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bundleBytes))
                    .toString();
                if (UNICODE_ESCAPE.matcher(text).find()) {
                    problems.add("the file contains \\u escapes instead of real characters");
                }
            } catch (CharacterCodingException notUtf8) {
                problems.add("the file is not valid UTF-8");
            }
            return problems;
        }

        static List<String> messageFormatProblems(Properties bundle) {
            return sortedKeys(bundle).stream().filter(key -> !formatsWithQuotesIntact(bundle.getProperty(key))).toList();
        }

        private static boolean formatsWithQuotesIntact(String value) {
            try {
                String formatted = new MessageFormat(value).format(DUMMY_ARGUMENTS);
                return countOf(formatted, '\'') == countOf(unescapedApostrophes(value), '\'');
            } catch (IllegalArgumentException invalidPattern) {
                return false;
            }
        }

        private static String unescapedApostrophes(String value) {
            return value.replace("''", "'");
        }

        private static long countOf(String text, char wanted) {
            return text.chars().filter(character -> character == wanted).count();
        }

        private static Set<String> placeholders(String value) {
            Set<String> found = new TreeSet<>();
            Matcher matcher = PLACEHOLDER.matcher(value);
            while (matcher.find()) {
                found.add(matcher.group(1));
            }
            return found;
        }

        private static List<String> sortedKeys(Properties bundle) {
            return bundle.stringPropertyNames().stream().sorted().collect(Collectors.toList());
        }
    }
}
