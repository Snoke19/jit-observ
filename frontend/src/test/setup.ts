import {configure} from '@testing-library/react';

// jsdom environments run in parallel; the 1s default is too tight for
// loader-driven views under load (observed as flaky findBy* timeouts).
// 3s outgrew the methods detail round-trip tests the same way — the same
// three passed isolated and timed out at 3s in every full-suite run.
configure({asyncUtilTimeout: 6000});
