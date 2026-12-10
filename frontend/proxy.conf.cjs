const target = process.env.SPRINGS_API_TARGET || 'http://localhost:8081';

module.exports = {
  '/auth/**': { target, changeOrigin: false },
  '/api/**': {
    target,
    changeOrigin: false,
    pathRewrite: { '^/api': '' },
  },
};
