package app.orchard.manager

import java.math.BigInteger

/**
 * Ed25519 群运算（扩展坐标，BigInteger 实现）。
 * 密码学上只用于 SPAKE2 的几次标量乘，性能足够。
 */
internal object Ed25519Group {

    private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val D: BigInteger = BigInteger.valueOf(-121665)
        .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val D2: BigInteger = D.multiply(BigInteger.valueOf(2)).mod(P)
    private val SQRT_M1: BigInteger = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).divide(BigInteger.valueOf(4)), P)

    val BASE: Point = decode(
        hexToBytes("5866666666666666666666666666666666666666666666666666666666666666"),
    ) ?: error("Ed25519 基点解压失败")

    /** 扩展坐标点：x = X/Z, y = Y/Z, T = XY/Z */
    class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger) {
        val isIdentity: Boolean get() = z.signum() == 0 || (x.signum() == 0 && y == z)
        fun negate() = Point(x.negate().mod(P), y, z, t.negate().mod(P))
    }

    fun identity(): Point = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    fun add(p: Point, q: Point): Point {
        val a = p.y.subtract(p.x).multiply(q.y.subtract(q.x)).mod(P)
        val b = p.y.add(p.x).multiply(q.y.add(q.x)).mod(P)
        val c = p.t.multiply(D2).multiply(q.t).mod(P)
        val d = p.z.multiply(BigInteger.valueOf(2)).multiply(q.z).mod(P)
        val e = b.subtract(a)
        val f = d.subtract(c)
        val g = d.add(c)
        val h = b.add(a)
        return Point(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
    }

    fun double(p: Point): Point {
        val a = p.x.multiply(p.x).mod(P)
        val b = p.y.multiply(p.y).mod(P)
        val c = p.z.multiply(p.z).multiply(BigInteger.valueOf(2)).mod(P)
        val h = a.add(b)
        val e = h.subtract(p.x.add(p.y).pow(2)).mod(P)
        val g = a.subtract(b)
        val f = c.add(g)
        return Point(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
    }

    fun multiply(scalar: BigInteger, base: Point): Point {
        var result = identity()
        var addend = base
        var k = scalar
        while (k.signum() > 0) {
            if (k.testBit(0)) result = add(result, addend)
            addend = double(addend)
            k = k.shiftRight(1)
        }
        return result
    }

    fun encode(point: Point): ByteArray {
        val zInv = point.z.modInverse(P)
        val x = point.x.multiply(zInv).mod(P)
        val y = point.y.multiply(zInv).mod(P)
        val out = toLittleEndian(y, 32)
        if (x.testBit(0)) out[31] = (out[31].toInt() or 0x80).toByte()
        return out
    }

    fun decode(data: ByteArray): Point? {
        if (data.size != 32) return null
        val copy = data.copyOf()
        val sign = (copy[31].toInt() and 0x80) != 0
        copy[31] = (copy[31].toInt() and 0x7f).toByte()
        val y = fromLittleEndian(copy)
        if (y >= P) return null
        val y2 = y.multiply(y).mod(P)
        val u = y2.subtract(BigInteger.ONE).mod(P)
        val v = D.multiply(y2).add(BigInteger.ONE).mod(P)
        val v3 = v.multiply(v).multiply(v).mod(P)
        val v7 = v3.multiply(v3).multiply(v).mod(P)
        val pow = P.subtract(BigInteger.valueOf(5)).divide(BigInteger.valueOf(8))
        var x = u.multiply(v3).multiply(u.multiply(v7).modPow(pow, P)).mod(P)
        val check = v.multiply(x).multiply(x).mod(P)
        if (check != u) {
            if (check != u.negate().mod(P)) return null
            x = x.multiply(SQRT_M1).mod(P)
        }
        if (x.negate().mod(P) < x) x = x.negate().mod(P)
        if (x.testBit(0) != sign) x = x.negate().mod(P)
        return Point(x, y, BigInteger.ONE, x.multiply(y).mod(P))
    }

    fun toLittleEndian(value: BigInteger, length: Int): ByteArray {
        val out = ByteArray(length)
        var v = value
        for (i in 0 until length) {
            out[i] = v.and(BigInteger.valueOf(0xff)).toByte()
            v = v.shiftRight(8)
        }
        return out
    }

    fun fromLittleEndian(data: ByteArray): BigInteger {
        val reversed = ByteArray(data.size)
        for (i in data.indices) reversed[i] = data[data.size - 1 - i]
        return BigInteger(1, reversed)
    }

    fun hexToBytes(text: String): ByteArray {
        val out = ByteArray(text.length / 2)
        for (i in out.indices) out[i] = text.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        return out
    }
}
