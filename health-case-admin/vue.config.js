const { defineConfig } = require('@vue/cli-service')
const configureSharedFrontend = require('../shared/frontend/webpack.cjs')
const apiTarget = process.env.VUE_APP_API_TARGET || 'http://localhost:8099'

module.exports = defineConfig({
  publicPath: '/admin/',
  chainWebpack: config => configureSharedFrontend(config, __dirname),
  devServer: {
    port: 8082,
    proxy: {
      '/api': {
        target: apiTarget,
        changeOrigin: true
      },
      '/upload': {
        target: apiTarget,
        changeOrigin: true
      }
    }
  }
})
