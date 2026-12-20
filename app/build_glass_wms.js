#!/usr/bin/env node
"use strict";

// Thin backward-compatible wrapper delegating to the single canonical Web Admin generator.
const { main } = require("../scripts/build-web-panels.js");
main();
