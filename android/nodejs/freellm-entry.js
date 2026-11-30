'use strict';
// Worker entry for FreeLLMAPI. The assemble script writes the real server path into FREELLM_MAIN.
const path = require('path');
const main = require('./freellm-main.json').main;
require(path.join(__dirname, 'freellmapi', main));
