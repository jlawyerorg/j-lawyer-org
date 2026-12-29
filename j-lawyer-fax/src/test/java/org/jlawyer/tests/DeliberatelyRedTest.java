package org.jlawyer.tests;

import org.junit.Assert;
import org.junit.Test;

/**
 * Counter-check for the pull request gate, never to be merged.
 */
public class DeliberatelyRedTest {

    @Test
    public void mustFail() {
        Assert.fail("deliberately red: the pull request build has to fail");
    }
}
