/* 统一 JWT 拦截：为 /api/ 请求自动附带 Bearer token，401 时跳转登录页 */
(function () {
  const TOKEN_KEY = 'my_agent_token';
  const LOGIN_PAGE = '/login.html';
  const rawFetch = window.fetch.bind(window);

  window.Auth = {
    getToken() {
      return localStorage.getItem(TOKEN_KEY) || '';
    },
    setToken(token) {
      if (token) localStorage.setItem(TOKEN_KEY, token);
      else localStorage.removeItem(TOKEN_KEY);
    },
    async logout() {
      const token = this.getToken();
      if (token) {
        try {
          await rawFetch('/api/auth/logout', {
            method: 'POST',
            headers: { 'Authorization': 'Bearer ' + token }
          });
        } catch (e) { /* 网络异常也清理本地令牌 */ }
      }
      this.setToken('');
      location.href = LOGIN_PAGE;
    }
  };

  window.fetch = function (input, init) {
    const url = typeof input === 'string' ? input : (input && input.url) || '';
    const options = Object.assign({}, init || {});
    if (url.startsWith('/api/')) {
      const baseHeaders = options.headers || (typeof input !== 'string' && input ? input.headers : undefined);
      const headers = new Headers(baseHeaders || {});
      const token = window.Auth.getToken();
      if (token && !headers.has('Authorization')) {
        headers.set('Authorization', 'Bearer ' + token);
      }
      options.headers = headers;
    }
    return rawFetch(input, options).then(res => {
      if (res.status === 401 && location.pathname !== LOGIN_PAGE) {
        window.Auth.setToken('');
        location.href = LOGIN_PAGE + '?redirect=' + encodeURIComponent(location.pathname + location.search);
      }
      return res;
    });
  };

  // 原生 EventSource 不能设置自定义请求头，改用 token 查询参数
  const NativeEventSource = window.EventSource;
  window.EventSource = function (url, config) {
    if (url && url.startsWith('/api/')) {
      const token = window.Auth.getToken();
      if (token) {
        url += (url.includes('?') ? '&' : '?') + 'token=' + encodeURIComponent(token);
      }
    }
    return new NativeEventSource(url, config);
  };
  window.EventSource.prototype = NativeEventSource.prototype;
})();
