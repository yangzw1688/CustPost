const { defineConfig } = require("@vue/cli-service")
const configureSharedFrontend = require("../shared/frontend/webpack.cjs")
const target = process.env.VUE_APP_API_TARGET || "http://localhost:8099"
module.exports = defineConfig({
  chainWebpack: config => configureSharedFrontend(config, __dirname),
  devServer: { port: 8081, proxy: { "/api": { target, changeOrigin: true }, "/upload": { target, changeOrigin: true } } }
})
