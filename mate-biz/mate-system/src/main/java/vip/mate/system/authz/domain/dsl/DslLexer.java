package vip.mate.system.authz.domain.dsl;

import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-dependency lexer for the MateCloud ReBAC Namespace DSL (RFC-065 §5.1).
 */
final class DslLexer {

    enum TokenType {
        IDENT, NUMBER,
        COLON, HASH, COMMA, LBRACKET, RBRACKET, LPAREN, RPAREN, WILDCARD,
        EOF
    }

    record Token(TokenType type, String text, int line, int col) {
    }

    private final String input;
    private int pos = 0;
    private int line = 1;
    private int col = 1;

    DslLexer(String input) {
        this.input = input == null ? "" : input;
    }

    List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();
        while (pos < input.length()) {
            char ch = input.charAt(pos);
            if (ch == ' ' || ch == '\t' || ch == '\r') {
                advance();
                continue;
            }
            if (ch == '\n') {
                pos++;
                line++;
                col = 1;
                continue;
            }
            // Comments: // ... or # ... (only when # starts a line or is preceded by whitespace)
            if (ch == '/' && peek(1) == '/') {
                skipLineComment();
                continue;
            }
            int startLine = line;
            int startCol = col;
            switch (ch) {
                case ':' -> {
                    if (peek(1) == '*') {
                        advance();
                        advance();
                        tokens.add(new Token(TokenType.WILDCARD, ":*", startLine, startCol));
                    } else {
                        advance();
                        tokens.add(new Token(TokenType.COLON, ":", startLine, startCol));
                    }
                }
                case '#' -> {
                    advance();
                    tokens.add(new Token(TokenType.HASH, "#", startLine, startCol));
                }
                case ',' -> {
                    advance();
                    tokens.add(new Token(TokenType.COMMA, ",", startLine, startCol));
                }
                case '[' -> {
                    advance();
                    tokens.add(new Token(TokenType.LBRACKET, "[", startLine, startCol));
                }
                case ']' -> {
                    advance();
                    tokens.add(new Token(TokenType.RBRACKET, "]", startLine, startCol));
                }
                case '(' -> {
                    advance();
                    tokens.add(new Token(TokenType.LPAREN, "(", startLine, startCol));
                }
                case ')' -> {
                    advance();
                    tokens.add(new Token(TokenType.RPAREN, ")", startLine, startCol));
                }
                default -> {
                    if (Character.isDigit(ch)) {
                        tokens.add(readNumber(startLine, startCol));
                    } else if (isIdentStart(ch)) {
                        tokens.add(readIdent(startLine, startCol));
                    } else {
                        throw new BizException(AuthzErrorCode.INVALID_DSL.getCode(),
                                "Unexpected character '" + ch + "' at line " + startLine + ", col " + startCol);
                    }
                }
            }
        }
        tokens.add(new Token(TokenType.EOF, "", line, col));
        return tokens;
    }

    private Token readNumber(int startLine, int startCol) {
        int start = pos;
        while (pos < input.length() && (Character.isDigit(input.charAt(pos)) || input.charAt(pos) == '.')) {
            advance();
        }
        return new Token(TokenType.NUMBER, input.substring(start, pos), startLine, startCol);
    }

    private Token readIdent(int startLine, int startCol) {
        int start = pos;
        while (pos < input.length() && isIdentPart(input.charAt(pos))) {
            advance();
        }
        return new Token(TokenType.IDENT, input.substring(start, pos), startLine, startCol);
    }

    private void skipLineComment() {
        while (pos < input.length() && input.charAt(pos) != '\n') {
            advance();
        }
    }

    private char peek(int offset) {
        int idx = pos + offset;
        return idx < input.length() ? input.charAt(idx) : '\0';
    }

    private void advance() {
        pos++;
        col++;
    }

    private static boolean isIdentStart(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || ch == '_';
    }

    private static boolean isIdentPart(char ch) {
        return isIdentStart(ch) || (ch >= '0' && ch <= '9');
    }
}
