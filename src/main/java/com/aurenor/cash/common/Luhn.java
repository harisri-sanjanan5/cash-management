package com.aurenor.cash.common;

/** Luhn mod-10 check digit, used for virtual account numbers. Detects all single-digit errors and most transpositions. */
public final class Luhn {

    private Luhn() {
    }

    public static int checkDigit(String digitsWithoutCheck) {
        int sum = 0;
        boolean doubleIt = true;
        for (int i = digitsWithoutCheck.length() - 1; i >= 0; i--) {
            int digit = digitsWithoutCheck.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return (10 - sum % 10) % 10;
    }

    public static boolean isValid(String number) {
        if (number == null || !number.matches("\\d{2,}")) {
            return false;
        }
        String body = number.substring(0, number.length() - 1);
        return checkDigit(body) == number.charAt(number.length() - 1) - '0';
    }
}
