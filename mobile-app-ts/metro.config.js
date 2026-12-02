// Monorepo: Metro debe ver shared-types/ y el node_modules hoisted de la raiz.
const { getDefaultConfig } = require('expo/metro-config');
const path = require('node:path');

const projectRoot = __dirname;
const workspaceRoot = path.resolve(projectRoot, '..');

const config = getDefaultConfig(projectRoot);

config.watchFolders = [workspaceRoot];
config.resolver.nodeModulesPaths = [
  path.resolve(projectRoot, 'node_modules'),
  path.resolve(workspaceRoot, 'node_modules'),
];
// Evita que Metro resuelva una segunda copia de react desde subcarpetas.
config.resolver.disableHierarchicalLookup = true;

module.exports = config;
