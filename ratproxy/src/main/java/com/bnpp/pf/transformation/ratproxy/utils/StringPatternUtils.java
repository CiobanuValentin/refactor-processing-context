package com.bnpp.pf.transformation.ratproxy.utils;

import lombok.experimental.UtilityClass;

import java.util.regex.Pattern;

// Neschimbat.
@UtilityClass
public class StringPatternUtils {
    public boolean patternMatches(String element, String regexPattern) {
        return Pattern.compile(regexPattern)
                .matcher(element)
                .matches();
    }
}
