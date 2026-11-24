import {configure} from '@testing-library/react';

// jsdom environments run in parallel; the 1s default is too tight for
// loader-driven views under load (observed as flaky findBy* timeouts).
configure({asyncUtilTimeout: 3000});
