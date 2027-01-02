/*******************************************************************************
 * Copyright (c) 2000, 2017 IBM Corporation and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     IBM Corporation - initial API and implementation
 *     Red Hat Inc. - Bug 462631
 *******************************************************************************/
package org.eclipse.swt.tests.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.lang.reflect.Modifier;

import org.eclipse.swt.graphics.Point;
import org.junit.jupiter.api.Test;

/**
 * Automated Test Suite for class org.eclipse.swt.graphics.Point
 *
 * @see org.eclipse.swt.graphics.Point
 */
public class Test_org_eclipse_swt_graphics_Point{

@Test
public void test_monitorStreamFieldIsBound() throws NoSuchFieldException {
	var type = Point.WithMonitor.class;
	var field = type.getDeclaredField("monitor");
	var streamField = ObjectStreamClass.lookup(type).getField("monitor");
	assertNotNull(streamField);
	assertEquals(field.getType(), streamField.getType());
	assertFalse(Modifier.isTransient(field.getModifiers()));
}

@Test
public void test_serializeWithoutMonitor() throws Exception {
	var original = new Point.WithMonitor(3, -4, null);
	var bytes = new ByteArrayOutputStream();
	try (var output = new ObjectOutputStream(bytes)) {
		output.writeObject(original);
	}
	try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
		var copy = (Point.WithMonitor) input.readObject();
		assertEquals(original, copy);
		assertNull(copy.getMonitor());
	}
}

@Test
public void test_ConstructorII() {
	// Test new Point (int x, int y)
	Point p = new Point(3, 4);
	assertEquals(3, p.x);
	assertEquals(4, p.y);

	p = new Point(-4, -3);
	assertEquals(-4, p.x);
	assertEquals(-3, p.y);

	p = new Point(500000, 700000);
	assertEquals(500000, p.x);
	assertEquals(700000, p.y);
}

@Test
public void test_equalsLjava_lang_Object() {
	Point p1 = new Point(5, 5);
	Point p2 = new Point(5, 5);
	assertTrue(p1.equals(p2), "Points should be equal");

	p1 = new Point(-5, -5);
	p2 = new Point(-5, -5);
	assertTrue(p1.equals(p2), "Points should be equal");

	p2 = new Point(3, 4);
	assertFalse(p1.equals(p2), "Points should not be equal");
}

@Test
public void test_hashCode() {
	Point p1 = new Point(5, 5);
	Point p2 = new Point(5, 5);
	assertEquals(p2.hashCode(), p1.hashCode(), "Points should have the same hashCode");
}

@Test
public void test_toString() {
	Point p = new Point(3, 4);
	assertNotNull(p.toString());
	assertTrue(p.toString().length() > 0);
	assertEquals("Point {3, 4}", p.toString());
}

@Test
public void test_OfFloat_clone() {
	Point.OfFloat pointOfInt = new Point.OfFloat(3, 4);
	Point.OfFloat clonedPointOfInt = pointOfInt.clone();
	assertEquals(pointOfInt, clonedPointOfInt);
	assertEquals(pointOfInt.x, clonedPointOfInt.x);
	assertEquals(pointOfInt.getX(), clonedPointOfInt.getX());
	assertEquals(pointOfInt.y, clonedPointOfInt.y);
	assertEquals(pointOfInt.getY(), clonedPointOfInt.getY());

	Point.OfFloat pointOfFloat = new Point.OfFloat(3.4f, 3.5f);
	Point.OfFloat clonedPointOfFloat = pointOfFloat.clone();
	assertEquals(pointOfFloat, clonedPointOfFloat);
	assertEquals(pointOfFloat.x, clonedPointOfFloat.x);
	assertEquals(pointOfFloat.getX(), clonedPointOfFloat.getX());
	assertEquals(pointOfFloat.y, clonedPointOfFloat.y);
	assertEquals(pointOfFloat.getY(), clonedPointOfFloat.getY());
}

}
