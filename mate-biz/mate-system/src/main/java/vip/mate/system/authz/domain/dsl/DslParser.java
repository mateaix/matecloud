package vip.mate.system.authz.domain.dsl;

import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.dsl.DslLexer.Token;
import vip.mate.system.authz.domain.dsl.DslLexer.TokenType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure recursive-descent parser for the MateCloud ReBAC Namespace DSL (RFC-065 §5.1).
 *
 * <pre>
 * schema       := "schema" "1.0" type_def+
 * type_def     := "type" IDENT ( "relations" relation_def+ )?
 * relation_def := "define" IDENT ":" expr
 * expr         := union_expr
 * union_expr   := inter_expr ( "or" inter_expr )*
 * inter_expr   := excl_expr  ( "and" excl_expr )*
 * excl_expr    := term       ( "but" "not" term )*
 * term         := direct_types | ttu_expr | IDENT | "(" expr ")"
 * direct_types := "[" type_ref ( "," type_ref )* "]"
 * type_ref     := IDENT ( "#" IDENT | ":*" )? ( "with" IDENT )?
 * ttu_expr     := IDENT "from" IDENT
 * </pre>
 */
public final class DslParser {

    private List<Token> tokens;
    private int idx;

    public AuthzSchema parse(String dsl) {
        if (dsl == null || dsl.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_DSL.getCode(), "DSL text must not be blank");
        }
        this.tokens = new DslLexer(dsl).tokenize();
        this.idx = 0;

        expectKeyword("schema");
        Token versionToken = expect(TokenType.NUMBER, "schema version (e.g. 1.0)");
        String version = versionToken.text();
        if (!"1.0".equals(version)) {
            throw syntaxError(versionToken, "Unsupported schema version '" + version + "' (expected 1.0)");
        }

        Map<String, TypeDefinition> types = new LinkedHashMap<>();
        while (!isAtEnd()) {
            TypeDefinition td = parseTypeDef();
            if (types.containsKey(td.name())) {
                throw new BizException(AuthzErrorCode.INVALID_DSL.getCode(),
                        "Duplicate type definition: " + td.name());
            }
            types.put(td.name(), td);
        }
        if (types.isEmpty()) {
            throw new BizException(AuthzErrorCode.INVALID_DSL.getCode(),
                    "Schema must define at least one type");
        }
        return new AuthzSchema(version, types);
    }

    private TypeDefinition parseTypeDef() {
        expectKeyword("type");
        Token nameToken = expect(TokenType.IDENT, "type name");
        String typeName = nameToken.text();
        Map<String, RelationDefinition> relations = new LinkedHashMap<>();
        if (matchKeyword("relations")) {
            if (!checkKeyword("define")) {
                throw syntaxError(peek(), "Expected 'define' after 'relations'");
            }
            while (checkKeyword("define")) {
                RelationDefinition rd = parseRelationDef();
                if (relations.containsKey(rd.name())) {
                    throw new BizException(AuthzErrorCode.INVALID_DSL.getCode(),
                            "Duplicate relation '" + rd.name() + "' in type '" + typeName + "'");
                }
                relations.put(rd.name(), rd);
            }
        }
        return new TypeDefinition(typeName, relations);
    }

    private RelationDefinition parseRelationDef() {
        expectKeyword("define");
        Token relName = expect(TokenType.IDENT, "relation name");
        expect(TokenType.COLON, "':'");
        RewriteExpr expr = parseUnionExpr();
        return new RelationDefinition(relName.text(), expr);
    }

    private RewriteExpr parseUnionExpr() {
        List<RewriteExpr> branches = new ArrayList<>();
        branches.add(parseIntersectionExpr());
        while (matchKeyword("or")) {
            branches.add(parseIntersectionExpr());
        }
        return branches.size() == 1 ? branches.get(0) : new RewriteExpr.UnionExpr(branches);
    }

    private RewriteExpr parseIntersectionExpr() {
        List<RewriteExpr> branches = new ArrayList<>();
        branches.add(parseExclusionExpr());
        while (matchKeyword("and")) {
            branches.add(parseExclusionExpr());
        }
        return branches.size() == 1 ? branches.get(0) : new RewriteExpr.IntersectionExpr(branches);
    }

    private RewriteExpr parseExclusionExpr() {
        RewriteExpr expr = parseTerm();
        while (matchKeyword("but")) {
            expectKeyword("not");
            RewriteExpr subtract = parseTerm();
            expr = new RewriteExpr.ExclusionExpr(expr, subtract);
        }
        return expr;
    }

    private RewriteExpr parseTerm() {
        Token current = peek();
        if (current.type() == TokenType.LBRACKET) {
            return parseDirectTypes();
        }
        if (current.type() == TokenType.LPAREN) {
            advance();
            RewriteExpr inner = parseUnionExpr();
            expect(TokenType.RPAREN, "')'");
            return inner;
        }
        if (current.type() == TokenType.IDENT) {
            Token first = advance();
            if (isReserved(first.text())) {
                throw syntaxError(first, "Unexpected keyword '" + first.text() + "' in expression");
            }
            if (matchKeyword("from")) {
                Token tupleset = expect(TokenType.IDENT, "tupleset relation name after 'from'");
                return new RewriteExpr.TupleToUsersetExpr(tupleset.text(), first.text());
            }
            return new RewriteExpr.ComputedUsersetExpr(first.text());
        }
        throw syntaxError(current, "Expected expression term");
    }

    private RewriteExpr.DirectExpr parseDirectTypes() {
        expect(TokenType.LBRACKET, "'['");
        List<DirectTypeConstraint> constraints = new ArrayList<>();
        if (peek().type() == TokenType.RBRACKET) {
            throw syntaxError(peek(), "Direct type constraint list '[]' must not be empty");
        }
        do {
            constraints.add(parseTypeRef());
        } while (match(TokenType.COMMA));
        expect(TokenType.RBRACKET, "']'");
        return new RewriteExpr.DirectExpr(constraints);
    }

    private DirectTypeConstraint parseTypeRef() {
        Token typeToken = expect(TokenType.IDENT, "subject type name");
        String subjectType = typeToken.text();
        String subjectRelation = "";
        boolean wildcard = false;
        if (match(TokenType.WILDCARD)) {
            wildcard = true;
        } else if (match(TokenType.HASH)) {
            subjectRelation = expect(TokenType.IDENT, "subject relation after '#'").text();
        }
        String conditionName = null;
        if (matchKeyword("with")) {
            conditionName = expect(TokenType.IDENT, "condition name after 'with'").text();
        }
        return new DirectTypeConstraint(subjectType, subjectRelation, wildcard, conditionName);
    }

    private boolean isReserved(String word) {
        return "or".equals(word) || "and".equals(word) || "but".equals(word)
                || "not".equals(word) || "from".equals(word) || "with".equals(word)
                || "type".equals(word) || "relations".equals(word) || "define".equals(word)
                || "schema".equals(word);
    }

    private boolean checkKeyword(String kw) {
        Token t = peek();
        return t.type() == TokenType.IDENT && kw.equals(t.text());
    }

    private boolean matchKeyword(String kw) {
        if (checkKeyword(kw)) {
            advance();
            return true;
        }
        return false;
    }

    private void expectKeyword(String kw) {
        Token t = peek();
        if (t.type() == TokenType.IDENT && kw.equals(t.text())) {
            advance();
            return;
        }
        throw syntaxError(t, "Expected keyword '" + kw + "'");
    }

    private boolean match(TokenType type) {
        if (peek().type() == type) {
            advance();
            return true;
        }
        return false;
    }

    private Token expect(TokenType type, String expectedDesc) {
        Token t = peek();
        if (t.type() == type) {
            return advance();
        }
        throw syntaxError(t, "Expected " + expectedDesc);
    }

    private Token peek() {
        return tokens.get(idx);
    }

    private Token advance() {
        return tokens.get(idx++);
    }

    private boolean isAtEnd() {
        return peek().type() == TokenType.EOF;
    }

    private BizException syntaxError(Token token, String msg) {
        return new BizException(AuthzErrorCode.INVALID_DSL.getCode(),
                msg + " at line " + token.line() + ", col " + token.col()
                        + " (found '" + token.text() + "')");
    }
}
