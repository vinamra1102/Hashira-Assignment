import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * Hashira Placements – shortest path to constant term c = P(0)
 * Method: Lagrange interpolation at x = 0 using exactly k points.
 *
 * Usage:
 *   javac FindC.java
 *   java FindC                 // auto-uses testcase1.json & testcase2.json if present
 *   java FindC file1.json ...  // or pass any JSON files
 *
 * JSON shape expected (no external JSON lib needed):
 * {
 *   "keys": {"n": ..., "k": ...},
 *   "1": {"base":"10","value":"123"},
 *   "2": {"base":"2","value":"101010"},
 *   ...
 * }
 */
public class FindC {

    // ---------------- Minimal exact Rational (BigInteger) ----------------
    static final class Rational {
        final BigInteger num; // can be negative
        final BigInteger den; // > 0

        Rational(BigInteger n, BigInteger d) {
            if (d.signum() == 0) throw new IllegalArgumentException("zero denominator");
            if (d.signum() < 0) { n = n.negate(); d = d.negate(); }
            BigInteger g = n.gcd(d);
            num = n.divide(g);
            den = d.divide(g);
        }

        static Rational of(BigInteger n) { return new Rational(n, BigInteger.ONE); }

        Rational add(Rational o) {
            BigInteger n = num.multiply(o.den).add(o.num.multiply(den));
            BigInteger d = den.multiply(o.den);
            return new Rational(n, d);
        }

        @Override public String toString() {
            return den.equals(BigInteger.ONE) ? num.toString() : (num + "/" + den);
        }
    }

    // ------------------------ Base conversion for y -----------------------
    static BigInteger parseInBase(String baseStr, String valueStr) {
        int base = Integer.parseInt(baseStr.trim());
        if (base < 2 || base > 36) throw new IllegalArgumentException("Unsupported base: " + base);
        String s = valueStr.trim();
        boolean neg = false;
        int i = 0;
        if (s.startsWith("-")) { neg = true; i = 1; }
        BigInteger b = BigInteger.valueOf(base);
        BigInteger v = BigInteger.ZERO;
        for (; i < s.length(); i++) {
            char ch = s.charAt(i);
            int d;
            if (ch >= '0' && ch <= '9') d = ch - '0';
            else if (ch >= 'a' && ch <= 'z') d = 10 + (ch - 'a');
            else if (ch >= 'A' && ch <= 'Z') d = 10 + (ch - 'A');
            else throw new IllegalArgumentException("Bad digit: " + ch);
            if (d >= base) throw new IllegalArgumentException("Digit out of range for base " + base + ": " + ch);
            v = v.multiply(b).add(BigInteger.valueOf(d));
        }
        return neg ? v.negate() : v;
    }

    // ----------------------------- Parsing -------------------------------
    static final Pattern K_PATTERN = Pattern.compile("\"k\"\\s*:\\s*(\\d+)");
    // Matches lines like: "12": { "base": "16", "value": "abc" }
    static final Pattern POINT_PATTERN = Pattern.compile(
        "\"(\\d+)\"\\s*:\\s*\\{\\s*\"base\"\\s*:\\s*\"(\\d+)\"\\s*,\\s*\"value\"\\s*:\\s*\"([0-9A-Za-z]+)\"\\s*\\}"
    );

    static final class Point {
        final BigInteger x, y;
        Point(BigInteger x, BigInteger y) { this.x = x; this.y = y; }
    }

    static final class Result {
        final int k;
        final Rational c;
        Result(int k, Rational c) { this.k = k; this.c = c; }
    }

    // --------------- Core: compute c = P(0) from JSON string --------------
    static Result computeCFromJson(String json) {
        // 1) get k
        Matcher mk = K_PATTERN.matcher(json);
        if (!mk.find()) throw new IllegalArgumentException("Missing keys.k");
        int k = Integer.parseInt(mk.group(1));
        if (k < 1) throw new IllegalArgumentException("Invalid k: " + k);

        // 2) collect (x,y)
        List<Point> pts = new ArrayList<>();
        Matcher mp = POINT_PATTERN.matcher(json);
        while (mp.find()) {
            String xStr = mp.group(1);
            String baseStr = mp.group(2);
            String valStr = mp.group(3);
            BigInteger x = new BigInteger(xStr);
            BigInteger y = parseInBase(baseStr, valStr);
            pts.add(new Point(x, y));
        }
        if (pts.size() < k) throw new IllegalArgumentException("Found only " + pts.size() + " points, but k = " + k);

        // sort by x and take first k distinct x's
        pts.sort(Comparator.comparing(p -> p.x));
        // (Optional) ensure distinct x's
        List<Point> chosen = new ArrayList<>();
        BigInteger lastX = null;
        for (Point p : pts) {
            if (lastX == null || !p.x.equals(lastX)) {
                chosen.add(p);
                lastX = p.x;
                if (chosen.size() == k) break;
            }
        }
        if (chosen.size() < k) throw new IllegalArgumentException("Not enough distinct x values to use k points.");

        // Lagrange at x=0:
        // c = sum_i  y_i * product_{j!=i} (-x_j) / product_{j!=i} (x_i - x_j)
        Rational c = Rational.of(BigInteger.ZERO);
        for (int i = 0; i < k; i++) {
            BigInteger num = chosen.get(i).y; // will multiply by ∏(-x_j)
            BigInteger prodNegX = BigInteger.ONE;
            BigInteger den = BigInteger.ONE;
            BigInteger xi = chosen.get(i).x;

            for (int j = 0; j < k; j++) if (j != i) {
                BigInteger xj = chosen.get(j).x;
                prodNegX = prodNegX.multiply(xj.negate()); // (-x_j)
                den = den.multiply(xi.subtract(xj));       // (x_i - x_j)
            }
            Rational term = new Rational(num.multiply(prodNegX), den);
            c = c.add(term);
        }

        return new Result(k, c);
    }

    // ------------------------------- Main --------------------------------
    public static void main(String[] args) throws Exception {
        List<String> files = new ArrayList<>();
        if (args.length == 0) {
            // default to testcase1.json / testcase2.json if present
            if (Files.exists(Path.of("testcase1.json"))) files.add("testcase1.json");
            if (Files.exists(Path.of("testcase2.json"))) files.add("testcase2.json");
            if (files.isEmpty()) {
                System.err.println("Usage: java FindC <testcase.json> [more.json ...]");
                System.exit(2);
            }
        } else {
            files.addAll(Arrays.asList(args));
        }

        for (String path : files) {
            String json = Files.readString(Path.of(path));
            try {
                Result r = computeCFromJson(json);
                System.out.println("File: " + path);
                System.out.println("k = " + r.k + "  (degree = " + (r.k - 1) + ")");
                System.out.println("c = " + r.c.toString());
                System.out.println();
            } catch (Exception ex) {
                System.out.println("File: " + path);
                System.out.println("ERROR: " + ex.getMessage());
                System.out.println();
            }
        }
    }
}
