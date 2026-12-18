const path = require('node:path')

module.exports = function configureSharedFrontend(config, projectDirectory) {
  config.resolve.alias.set('@shared', __dirname)
  // 共享组件从使用它的 Vue 项目解析依赖。
  config.resolve.modules.add(path.join(projectDirectory, 'node_modules'))
}
