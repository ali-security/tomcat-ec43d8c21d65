/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.coyote.http2;

import java.nio.ByteBuffer;

import org.junit.Assert;
import org.junit.Test;

import org.apache.tomcat.util.http.parser.HttpParser;


public class TestHPackHuffman {

    /*
     * Long enough that the Huffman encoded form of the test data is always shorter than the plain text form, whatever
     * the character under test is.
     */
    private static final String PADDING = "aaaaaaaaaaaaaaaaaaaa";

    /*
     * This specific String exposed an edge case that triggered an unexpected HPACK parsing failure.
     */
    @Test
    public void testValueLeftBrace() throws Exception {
        ByteBuffer buf = ByteBuffer.allocate(10);
        String data = "x-value{";
        HPackHuffman.encode(buf, data);

        buf.flip();
        // Remove the header byte (in Tomcat this is parsed before the bytes are passed to the HPACK decoder)
        buf.get();

        StringBuilder target = new StringBuilder();
        HPackHuffman.decode(buf, buf.remaining(), target, false);

        Assert.assertEquals("Value changed after encode/decode roundtrip", data, target.toString());
    }


    /*
     * A Huffman encoded HTTP/2 header field name must be a token and must be lower case. Anything else must be
     * rejected, wherever in the field name it appears.
     */
    @Test
    public void testFieldNameFullRange() throws Exception {
        for (int i = 0; i < 256; i++) {
            char c = (char) i;
            boolean valid = HttpParser.isToken(c) && !Character.isUpperCase(c);
            doTestDecode(PADDING + c + PADDING, true, valid);
            doTestDecode(c + PADDING, true, valid);
            doTestDecode(PADDING + c, true, valid);
        }
    }


    /*
     * A Huffman encoded HTTP/2 header field value must be field-content. The first and the last character must be a
     * field-vchar which means that - unlike the middle of the value - SP and HTAB are not permitted.
     */
    @Test
    public void testFieldValueFullRange() throws Exception {
        for (int i = 0; i < 256; i++) {
            char c = (char) i;
            doTestDecode(PADDING + c + PADDING, false, HttpParser.isFieldContent(c));
            doTestDecode(c + PADDING, false, HttpParser.isFieldVChar(c));
            doTestDecode(PADDING + c, false, HttpParser.isFieldVChar(c));
        }
    }


    private void doTestDecode(String data, boolean isFieldName, boolean valid) throws Exception {
        ByteBuffer buf = ByteBuffer.allocate(1024);
        Assert.assertTrue("Unable to Huffman encode [" + toDebugString(data) + "]", HPackHuffman.encode(buf, data));

        buf.flip();
        // Remove the header byte (in Tomcat this is parsed before the bytes are passed to the HPACK decoder)
        buf.get();

        StringBuilder target = new StringBuilder();
        try {
            HPackHuffman.decode(buf, buf.remaining(), target, isFieldName);
            Assert.assertTrue("Expected [" + toDebugString(data) + "] to be rejected", valid);
            Assert.assertEquals(data, target.toString());
        } catch (IllegalArgumentException iae) {
            Assert.assertFalse("Did not expect [" + toDebugString(data) + "] to be rejected", valid);
        }
    }


    private static String toDebugString(String data) {
        StringBuilder sb = new StringBuilder(data.length() * 4);
        for (int i = 0; i < data.length(); i++) {
            sb.append("0x");
            sb.append(Integer.toHexString(data.charAt(i)));
            sb.append(' ');
        }
        return sb.toString();
    }
}
