/**
 * Data Matrix（ECC 200）编码，生成 SVG。只实现标签需要的部分：正方形符号、ASCII 编码（数字两位一组），最多 144 个数据码字。
 * 亚马逊透明码（AZ: / ZA: + 26 位）和 GS1 编码（以 01 + 14 位 GTIN 开头，加 FNC1 起始符）都在这个范围内
 */

/** 边长、数据码字数、纠错码字数、每边的数据区数 */
const SIZES = [
  [10, 3, 5, 1],
  [12, 5, 7, 1],
  [14, 8, 10, 1],
  [16, 12, 12, 1],
  [18, 18, 14, 1],
  [20, 22, 18, 1],
  [22, 30, 20, 1],
  [24, 36, 24, 1],
  [26, 44, 28, 1],
  [32, 62, 36, 2],
  [36, 86, 42, 2],
  [40, 114, 48, 2],
  [44, 144, 56, 2]
]
const PAD = 129
const FNC1 = 232

// GF(256)，本原多项式 x^8 + x^5 + x^3 + x^2 + 1
const EXP = []
const LOG = []
for (let i = 0, x = 1; i < 255; i++) {
  EXP[i] = x
  LOG[x] = i
  x <<= 1
  if (x & 256) x ^= 0x12d
}
const mul = (a, b) => (a && b ? EXP[(LOG[a] + LOG[b]) % 255] : 0)

/** 文本 → 码字；含 ASCII 以外的字符时抛出错误 */
function encode(text, gs1) {
  const out = gs1 ? [FNC1] : []
  for (let i = 0; i < text.length; i++) {
    const c = text.charCodeAt(i)
    if (c > 127) throw new Error('Data Matrix: ASCII only')
    const pair = text.slice(i, i + 2)
    if (/^\d\d$/.test(pair)) {
      out.push(130 + Number(pair))
      i++
    } else out.push(c + 1)
  }
  return out
}

/** Reed-Solomon 纠错码字 */
function errorCodewords(data, n) {
  let gen = [1]
  for (let i = 1; i <= n; i++) {
    const next = new Array(gen.length + 1).fill(0)
    gen.forEach((g, k) => {
      next[k] ^= g
      next[k + 1] ^= mul(g, EXP[i % 255])
    })
    gen = next
  }
  const rem = new Array(n).fill(0)
  for (const d of data) {
    const f = d ^ rem[0]
    for (let k = 0; k < n; k++) rem[k] = (k + 1 < n ? rem[k + 1] : 0) ^ mul(f, gen[k + 1])
  }
  return rem
}

/** 码字放入数据区（ISO/IEC 16022 附录 F 的放置规则），返回 size × size 的 0 / 1 */
function place(codewords, size) {
  const grid = Array.from({ length: size }, () => new Array(size).fill(null))
  let pos = 0
  const module = (r, c, bit, cw) => {
    if (r < 0) {
      r += size
      c += 4 - ((size + 4) % 8)
    }
    if (c < 0) {
      c += size
      r += 4 - ((size + 4) % 8)
    }
    grid[r][c] = (cw >> (8 - bit)) & 1
  }
  const put = (cells) => {
    const cw = codewords[pos++]
    cells.forEach(([r, c], i) => module(r, c, i + 1, cw))
  }
  const utah = (r, c) => put([[r - 2, c - 2], [r - 2, c - 1], [r - 1, c - 2], [r - 1, c - 1], [r - 1, c], [r, c - 2], [r, c - 1], [r, c]])
  const n = size
  let r = 4
  let c = 0
  do {
    if (r === n && c === 0) put([[n - 1, 0], [n - 1, 1], [n - 1, 2], [0, n - 2], [0, n - 1], [1, n - 1], [2, n - 1], [3, n - 1]])
    if (r === n - 2 && c === 0 && n % 4) put([[n - 3, 0], [n - 2, 0], [n - 1, 0], [0, n - 4], [0, n - 3], [0, n - 2], [0, n - 1], [1, n - 1]])
    if (r === n - 2 && c === 0 && n % 8 === 4) put([[n - 3, 0], [n - 2, 0], [n - 1, 0], [0, n - 2], [0, n - 1], [1, n - 1], [2, n - 1], [3, n - 1]])
    if (r === n + 4 && c === 2 && !(n % 8)) put([[n - 1, 0], [n - 1, n - 1], [0, n - 3], [0, n - 2], [0, n - 1], [1, n - 3], [1, n - 2], [1, n - 1]])
    do {
      if (r < n && c >= 0 && grid[r][c] === null) utah(r, c)
      r -= 2
      c += 2
    } while (r >= 0 && c < n)
    r += 1
    c += 3
    do {
      if (r >= 0 && c < n && grid[r][c] === null) utah(r, c)
      r += 2
      c -= 2
    } while (r < n && c >= 0)
    r += 3
    c += 1
  } while (r < n || c < n)
  if (grid[n - 1][n - 1] === null) {
    grid[n - 1][n - 1] = grid[n - 2][n - 2] = 1
    grid[n - 1][n - 2] = grid[n - 2][n - 1] = 0
  }
  return grid
}

/** 完整符号（含定位边与时钟边）的 0 / 1 矩阵 */
export function dataMatrix(text, { gs1 = false } = {}) {
  const data = encode(String(text), gs1)
  const spec = SIZES.find((s) => s[1] >= data.length)
  if (!spec) throw new Error('Data Matrix: too long')
  const [size, capacity, ec, regions] = spec
  if (data.length < capacity) {
    data.push(PAD)
    while (data.length < capacity) {
      const v = PAD + ((149 * (data.length + 1)) % 253) + 1
      data.push(v > 254 ? v - 254 : v)
    }
  }
  const inner = size - 2 * regions
  const grid = place([...data, ...errorCodewords(data, ec)], inner)
  const region = size / regions
  const cells = region - 2
  return Array.from({ length: size }, (_, r) =>
    Array.from({ length: size }, (_, c) => {
      const rr = r % region
      const cc = c % region
      if (cc === 0 || rr === region - 1) return 1
      if (rr === 0) return cc % 2 ? 0 : 1
      if (cc === region - 1) return rr % 2
      return grid[Math.floor(r / region) * cells + rr - 1][Math.floor(c / region) * cells + cc - 1]
    })
  )
}

/** SVG 文本（不含静区，由标签的留白保证） */
export function dataMatrixSvg(text, options) {
  const m = dataMatrix(text, options)
  const path = m.flatMap((row, y) => row.map((v, x) => (v ? `M${x} ${y}h1v1h-1z` : ''))).join('')
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${m.length} ${m.length}" shape-rendering="crispEdges"><path d="${path}" fill="#000"/></svg>`
}
