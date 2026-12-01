/* 旧内核兼容层：TCL 电视的 WebView 是 52.0.2743.100（Chrome 52 / Android 7.1.2）。
 * MoYu 1.2.8 的脚本用了 Chrome 80+ 语法，已由 esbuild 降到 ES5；
 * 这里补上降级产物与页面仍然会用到、但 Chrome 52 没有的 4 个运行时 API。
 * 必须在本页其它脚本之前执行（index.html 里插在第一个 <script> 之前，不带 defer）。
 */
(function (w) {
  'use strict';
  if (!w) { return; }

  if (!Object.entries) {
    Object.entries = function (o) {
      var r = [], k;
      for (k in o) { if (Object.prototype.hasOwnProperty.call(o, k)) { r.push([k, o[k]]); } }
      return r;
    };
  }
  if (!Object.values) {
    Object.values = function (o) {
      var r = [], k;
      for (k in o) { if (Object.prototype.hasOwnProperty.call(o, k)) { r.push(o[k]); } }
      return r;
    };
  }
  /* esbuild 把对象展开降级成 __spreadProps，它要 Object.getOwnPropertyDescriptors（Chrome 54）。 */
  if (!Object.getOwnPropertyDescriptors) {
    Object.getOwnPropertyDescriptors = function (o) {
      var r = {}, k, s;
      Object.getOwnPropertyNames(o).forEach(function (k) {
        r[k] = Object.getOwnPropertyDescriptor(o, k);
      });
      s = Object.getOwnPropertySymbols ? Object.getOwnPropertySymbols(o) : [];
      for (var i = 0; i < s.length; i++) {
        r[s[i]] = Object.getOwnPropertyDescriptor(o, s[i]);
      }
      return r;
    };
  }
  if (!Array.prototype.at) {
    Object.defineProperty(Array.prototype, 'at', {
      value: function (n) { n = Math.trunc(n) || 0; if (n < 0) { n += this.length; } return this[n]; },
      writable: true, configurable: true
    });
  }
  if (!String.prototype.at) {
    Object.defineProperty(String.prototype, 'at', {
      value: function (n) { n = Math.trunc(n) || 0; if (n < 0) { n += this.length; } return this[n]; },
      writable: true, configurable: true
    });
  }
  if (!w.Promise.allSettled) {
    w.Promise.allSettled = function (list) {
      return w.Promise.all(Array.prototype.map.call(list, function (p) {
        return w.Promise.resolve(p).then(
          function (v) { return { status: 'fulfilled', value: v }; },
          function (e) { return { status: 'rejected', reason: e }; }
        );
      }));
    };
  }
  if (!w.globalThis) { w.globalThis = w; }
}(typeof window !== 'undefined' ? window : this));
